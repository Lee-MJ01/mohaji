package com.ssafy.bu0305.ai.itinerary;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Day;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Item;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Move;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Region;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.mapper.AttractionMapper;

/** U7: 여러 도시 초안에서 장소 바꾸기·좌표 보강 뒤에도 dayRegions·moves 가 유지되는지 검증 */
class DraftSwapServiceMultiCityTest {

    AttractionMapper attractionMapper;
    DraftSwapService service;

    @BeforeEach
    void setUp() {
        attractionMapper = mock(AttractionMapper.class);
        service = new DraftSwapService(attractionMapper);
    }

    private static Attraction attr(int no, String title, Integer areaCode, double lat, double lng) {
        Attraction a = new Attraction();
        a.setNo(no);
        a.setTitle(title);
        a.setContentTypeId(12);
        a.setContentTypeName("관광지");
        a.setAreaCode(areaCode);
        a.setLatitude(lat);
        a.setLongitude(lng);
        return a;
    }

    private static ItineraryDraft multiCityDraft() {
        LocalDate d1 = LocalDate.of(2026, 5, 1);
        List<Region> dayRegions = List.of(new Region(1, null, "서울"), new Region(6, null, "부산"));
        List<Move> moves = List.of(new Move(2, "서울", "부산", "TRAIN", "KTX", "011",
                "S1", "서울역", "B1", "부산역", "08:00", "10:40", 160, 59800, false, true));
        return new ItineraryDraft(
                "d-mc", "c-mc", "서울 → 부산 1박 2일", new Region(1, null, "서울 → 부산"),
                d1, d1.plusDays(1), 2, List.of(), "AI",
                List.of(
                        new Day(1, d1, null, List.of(
                                new Item(1, 100, "경복궁", "관광지", "10:00", 90, "궁궐", null))),
                        new Day(2, d1.plusDays(1), null, List.of(
                                new Item(1, 200, "해운대", "관광지", "12:00", 90, "바다", null)))),
                List.of(), List.of(), null, false, null, null, "TRANSIT", null, null, null,
                dayRegions, moves);
    }

    @Test
    void swap과_enrichCoordinates_뒤에도_dayRegions와_moves가_남는다() {
        ItineraryDraft base = multiCityDraft();
        when(attractionMapper.selectByNo(201)).thenReturn(attr(201, "광안리", 6, 35.153, 129.118));
        when(attractionMapper.selectByNos(any())).thenReturn(List.of(
                attr(100, "경복궁", 1, 37.579, 126.977),
                attr(200, "해운대", 6, 35.158, 129.160)));

        ItineraryDraft enriched = service.enrichCoordinates(base);
        assertEquals(base.dayRegions(), enriched.dayRegions());
        assertEquals(base.moves(), enriched.moves());

        ItineraryDraft swapped = service.swap(base, 2, 1, 201);
        assertEquals(201, swapped.days().get(1).items().get(0).attractionNo());
        assertEquals(base.dayRegions(), swapped.dayRegions());
        assertEquals(base.moves(), swapped.moves());
    }

    @Test
    void alternatives에서_대상_관광지_areaCode가_없으면_해당_일차_dayRegions_시도코드를_쓴다() {
        ItineraryDraft base = multiCityDraft();
        when(attractionMapper.selectByNo(200)).thenReturn(attr(200, "해운대", null, 35.158, 129.160));
        when(attractionMapper.selectNearbyByTypes(any(), any(), anyDouble(), anyDouble(), anyDouble(), any(), anyInt()))
                .thenReturn(List.of(
                        attr(201, "광안리", 6, 35.153, 129.118),
                        attr(202, "동백섬", 6, 35.151, 129.152),
                        attr(203, "송정해수욕장", 6, 35.178, 129.199)));

        service.alternatives(base, 2, 1);

        verify(attractionMapper).selectNearbyByTypes(eq(6), any(), anyDouble(), anyDouble(), anyDouble(), any(), anyInt());
    }
}
