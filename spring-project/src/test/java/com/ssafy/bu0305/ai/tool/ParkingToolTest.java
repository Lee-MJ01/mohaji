package com.ssafy.bu0305.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;

import com.ssafy.bu0305.ai.resource.ToolTrace;
import com.ssafy.bu0305.ai.resource.dto.ParkingInfo;
import com.ssafy.bu0305.ai.resource.dto.ParkingInfo.Lot;
import com.ssafy.bu0305.ai.tool.PlaceFinder.Found;
import com.ssafy.bu0305.ai.tool.PlaceFinder.Spot;
import com.ssafy.bu0305.external.KakaoLocalClient.NearPlace;
import com.ssafy.bu0305.model.dto.ParkingDtos.ParkingLot;
import com.ssafy.bu0305.model.dto.ParkingDtos.ParkingResponse;
import com.ssafy.bu0305.model.service.ParkingFeeIndex;
import com.ssafy.bu0305.model.service.ParkingService;

/** 주차장 도구 : 요금 표시, 500m 안에 없을 때 넓혀 찾기, 조회 실패, 겹치는 이름 */
class ParkingToolTest {

    private final PlaceFinder places = mock(PlaceFinder.class);
    private final ParkingService parking = mock(ParkingService.class);
    private final ParkingFeeIndex feeIndex = mock(ParkingFeeIndex.class);
    private final ToolTrace trace = new ToolTrace();

    @BeforeEach
    void setUp() {
        when(places.find("해운대")).thenReturn(Found.of(new Spot("해운대해수욕장", 35.1587, 129.1604, 6, "부산", "해운대구", "부산 해운대구", false, null)));
        when(feeIndex.ready()).thenReturn(true);
    }

    private ParkingInfo ask(String place, Integer stay) {
        return new ParkingTool(places, parking, feeIndex).findParking(place, stay, new ToolContext(Map.of(AiToolSupport.TRACE, trace)));
    }

    /** 해운대해수욕장에서 북쪽으로 distance(m) */
    private static ParkingLot lot(String name, int distance, Integer fee) {
        return new ParkingLot(name, "부산 해운대구", distance, 35.1587 + distance / 111_195.0, 129.1604, null, null, fee);
    }

    @Test
    void 가까운_주차장과_두_시간_예상_요금을_주고_모르는_요금은_모른다고_한다() {
        when(parking.near(35.1587, 129.1604, 120)).thenReturn(new ParkingResponse(true,
                List.of(lot("해운대광장 공영주차장", 120, 6000), lot("무료 주차장", 200, 0), lot("호텔 주차장", 300, null))));

        ParkingInfo r = ask("해운대", null);

        assertThat(r.found()).isTrue();
        assertThat(r.place()).isEqualTo("해운대해수욕장 (부산 해운대구)");
        assertThat(r.stayMinutes()).isEqualTo(120);
        assertThat(r.lots()).containsExactly(new Lot("해운대광장 공영주차장", "부산 해운대구", 120, "2시간에 약 6,000원"),
                new Lot("무료 주차장", "부산 해운대구", 200, "무료"), new Lot("호텔 주차장", "부산 해운대구", 300, "요금 정보 없음"));
        assertThat(trace.last().summary()).contains("해운대해수욕장", "3곳");
    }

    @Test
    void 주차장이_넓게_찾아도_없으면_없다고_한다() {
        when(parking.near(anyDouble(), anyDouble(), anyInt())).thenReturn(new ParkingResponse(true, List.of()));

        ParkingInfo r = ask("해운대", 5000);

        assertThat(r.found()).isTrue();
        assertThat(r.lots()).isEmpty();
        assertThat(r.notes()).anyMatch(n -> n.contains("1.5km 안에서 주차장을 찾지 못했어요"));
        verify(parking).near(anyDouble(), anyDouble(), eq(1440)); // 하루까지만
    }

    @Test
    void 가까이에_없으면_넓게_찾고_말한_장소에서_잰_거리를_밝힌다() {
        when(parking.near(35.1587, 129.1604, 120)).thenReturn(new ParkingResponse(true, List.of()));
        when(places.nearestParking(any(), eq(ParkingTool.FAR_METERS))).thenReturn(new NearPlace("1", "먼 주차장", "부산 해운대구", 35.1659, 129.1604, 800, null));
        when(parking.near(35.1659, 129.1604, 120)).thenReturn(new ParkingResponse(true, List.of(
                new ParkingLot("먼 주차장", "부산 해운대구", 0, 35.1587 + 800 / 111_195.0, 129.1604, null, null, 0))));

        ParkingInfo r = ask("해운대", null);

        assertThat(r.lots()).containsExactly(new Lot("먼 주차장", "부산 해운대구", 800, "무료"));
        assertThat(r.notes()).anyMatch(n -> n.contains("500m 안에는 없어"));
    }

    @Test
    void 요금_자료가_준비되기_전이면_요금이_없다고_하지_않는다() {
        when(feeIndex.ready()).thenReturn(false);
        when(parking.near(anyDouble(), anyDouble(), anyInt())).thenReturn(new ParkingResponse(true, List.of(lot("해운대광장 공영주차장", 120, null))));

        ParkingInfo r = ask("해운대", null);

        assertThat(r.lots()).singleElement().satisfies(l -> assertThat(l.fee()).isEqualTo("요금 확인 못 함"));
        assertThat(r.notes()).anyMatch(n -> n.contains("요금 자료를 아직 불러오지 못해"));
    }

    @Test
    void 조회에_실패하면_없다고_하지_않는다() {
        when(parking.near(anyDouble(), anyDouble(), anyInt())).thenReturn(new ParkingResponse(false, List.of()));

        ParkingInfo r = ask("해운대", 60);

        assertThat(r.found()).isFalse();
        assertThat(r.notes()).containsExactly("지금은 주차장을 조회하지 못했어요.");
    }

    @Test
    void 이름이_겹치면_후보를_주고_도시_이름이면_기준_지점을_밝힌다() {
        when(places.find("중구")).thenReturn(new Found(null, List.of(), List.of("서울 중구", "부산 중구"), "여러 곳이에요."));
        when(places.find("강릉")).thenReturn(Found.of(new Spot("강릉시청", 37.75, 128.87, 32, "강원", "강릉시", "강원 강릉시", true, "'강릉' 기준 지점 : 강릉시청.")));
        when(parking.near(anyDouble(), anyDouble(), anyInt())).thenReturn(new ParkingResponse(true, List.of(lot("시청 주차장", 50, 0))));

        assertThat(ask("중구", null).candidates()).containsExactly("서울 중구", "부산 중구");
        verifyNoInteractions(parking);
        assertThat(ask("강릉", null).notes()).anyMatch(n -> n.contains("강릉시청") && n.contains("장소 이름을 알면"));
    }
}
