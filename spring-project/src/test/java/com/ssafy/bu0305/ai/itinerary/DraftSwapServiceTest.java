package com.ssafy.bu0305.ai.itinerary;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.ssafy.bu0305.ai.dto.DraftAlternative;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Alt;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Day;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Item;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Region;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.mapper.AttractionMapper;

/** F3: AI 초안 좌표 보강·LLM 없는 근처 교체 후보 조회·1클릭 교체 단위 테스트 */
class DraftSwapServiceTest {

    AttractionMapper attractionMapper;
    DraftSwapService service;

    @BeforeEach
    void setUp() {
        attractionMapper = mock(AttractionMapper.class);
        service = new DraftSwapService(attractionMapper);
    }

    private static Attraction attr(int no, String title, int typeId, double lat, double lng, String img) {
        Attraction a = new Attraction();
        a.setNo(no);
        a.setTitle(title);
        a.setContentTypeId(typeId);
        a.setContentTypeName(typeId == 39 ? "음식점" : typeId == 14 ? "문화시설" : "관광지");
        a.setAreaCode(6);
        a.setLatitude(lat);
        a.setLongitude(lng);
        a.setAddr1("부산 해운대구");
        a.setFirstImage1(img);
        return a;
    }

    private static ItineraryDraft sampleDraft() {
        LocalDate d1 = LocalDate.of(2026, 12, 20);
        return new ItineraryDraft(
                "draft-1", "conv-1", "부산 1박 2일", new Region(6, null, "부산"),
                d1, d1.plusDays(1), 2, List.of(), "AI",
                List.of(new Day(1, d1, null, List.of(
                        new Item(1, 100, "국제시장", "관광지", "10:00", 90, "대표 시장", new Alt(202, "부산박물관")),
                        new Item(2, 200, "해운대 팥빙수", "음식점", "18:00", 60, "저녁", null)))),
                List.of(), List.of(), null, false);
    }

    @Test
    void enrichCoordinates_기존_초안의_빈_좌표를_일괄_보강한다() {
        Attraction a1 = attr(100, "국제시장", 12, 35.101, 129.028, null);
        Attraction a2 = attr(200, "해운대 팥빙수", 39, 35.158, 129.160, null);
        when(attractionMapper.selectByNos(any())).thenReturn(List.of(a1, a2));

        ItineraryDraft enriched = service.enrichCoordinates(sampleDraft());

        Item first = enriched.days().get(0).items().get(0);
        Item second = enriched.days().get(0).items().get(1);
        assertEquals(35.101, first.lat());
        assertEquals(129.028, first.lng());
        assertEquals(35.158, second.lat());
        assertEquals(129.160, second.lng());
    }

    @Test
    void alternatives_저녁_음식점_교체시_디저트보다_일반_식당을_우선하고_최대_3곳을_고른다() {
        Attraction target = attr(200, "해운대 팥빙수", 39, 35.158, 129.160, null);
        when(attractionMapper.selectByNo(200)).thenReturn(target);

        Attraction cafe = attr(201, "해운대 카페", 39, 35.159, 129.161, "http://img/1.jpg");
        Attraction meal1 = attr(202, "해운대 돼지국밥", 39, 35.160, 129.162, "http://img/2.jpg");
        Attraction meal2 = attr(203, "광안리 횟집", 39, 35.162, 129.163, "http://img/3.jpg");
        Attraction meal3 = attr(204, "동백 해물탕", 39, 35.164, 129.164, null);
        when(attractionMapper.selectNearbyByTypes(any(), any(), anyDouble(), anyDouble(), anyDouble(), any(), anyInt()))
                .thenReturn(List.of(cafe, meal1, meal2, meal3));

        List<DraftAlternative> alts = service.alternatives(sampleDraft(), 1, 2);

        assertEquals(3, alts.size());
        assertTrue(alts.stream().noneMatch(a -> a.attractionNo() == 201), "저녁 식사 후보는 일반 식당이 카페보다 우선");
        assertEquals(202, alts.get(0).attractionNo());
    }

    @Test
    void swap_대상_장소를_교체하고_시각은_유지하며_다른_항목의_겹치는_비대안도_비운다() {
        Attraction next = attr(202, "부산박물관", 14, 35.130, 129.093, "http://img/m.jpg");
        when(attractionMapper.selectByNo(202)).thenReturn(next);
        when(attractionMapper.selectByNos(any())).thenReturn(List.of(attr(100, "국제시장", 12, 35.101, 129.028, null)));

        ItineraryDraft updated = service.swap(sampleDraft(), 1, 2, 202);

        Item first = updated.days().get(0).items().get(0);
        Item swapped = updated.days().get(0).items().get(1);
        assertEquals(202, swapped.attractionNo());
        assertEquals("부산박물관", swapped.name());
        assertEquals("18:00", swapped.time());
        assertEquals(60, swapped.stayMin());
        assertEquals(35.130, swapped.lat());
        assertNull(first.indoorAlt(), "새로 넣은 장소가 다른 항목의 비 대안과 겹치면 비운다");
    }

    @Test
    void swap_이미_일정에_들어있는_장소는_409_충돌() {
        ApiException e = assertThrows(ApiException.class, () -> service.swap(sampleDraft(), 1, 2, 100));
        assertEquals(HttpStatus.CONFLICT, e.getStatus());
    }

    @Test
    void swap_없는_일차나_순서는_404() {
        ApiException e = assertThrows(ApiException.class, () -> service.swap(sampleDraft(), 3, 1, 999));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatus());
    }
}
