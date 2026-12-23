package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ssafy.bu0305.ai.itinerary.DraftPlanConverter;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Day;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Item;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Move;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Region;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.Plan;
import com.ssafy.bu0305.model.dto.PlanRegion;
import com.ssafy.bu0305.model.dto.PlanRequest;
import com.ssafy.bu0305.model.dto.PlanTransit;
import com.ssafy.bu0305.model.mapper.PlanItemMapper;
import com.ssafy.bu0305.model.mapper.PlanMapper;
import com.ssafy.bu0305.model.mapper.PlanRegionMapper;
import com.ssafy.bu0305.model.mapper.PlanTransitMapper;

import tools.jackson.databind.json.JsonMapper;

/** U7/U8: 여러 도시 초안 저장 시 PlanTransit 이 맞는 지역 블록에 붙고 키·날짜가 맞춰지는지 검증 */
@ExtendWith(MockitoExtension.class)
class PlanServiceMultiCityTransitTest {

    @Mock
    PlanMapper planMapper;
    @Mock
    PlanItemMapper planItemMapper;
    @Mock
    PlanRegionMapper planRegionMapper;
    @Mock
    PlanTransitMapper planTransitMapper;
    @Mock
    PopularRegionService popularRegionService;
    @Mock
    AdminLogService adminLogService;
    @InjectMocks
    PlanServiceImpl service;

    private static final LocalDate D1 = LocalDate.of(2026, 5, 1);

    private static Member member(String id) {
        Member m = new Member();
        m.setUserId(id);
        m.setRole("USER");
        return m;
    }

    private static Attraction area(int no, int areaCode, Integer gugun, String sidoName, String gugunName) {
        Attraction a = new Attraction();
        a.setNo(no);
        a.setAreaCode(areaCode);
        a.setSiGunGuCode(gugun);
        a.setSidoName(sidoName);
        a.setGugunName(gugunName);
        return a;
    }

    private void stubPlanAndRegions(int planId, int firstRegionId) {
        when(planMapper.insert(any())).thenAnswer(inv -> {
            ((Plan) inv.getArgument(0)).setPlanId(planId);
            return 1;
        });
        int[] next = { firstRegionId };
        when(planRegionMapper.insert(any())).thenAnswer(inv -> {
            ((PlanRegion) inv.getArgument(0)).setRegionId(next[0]++);
            return 1;
        });
    }

    @Test
    @SuppressWarnings("unchecked")
    void 여러_도시_초안을_저장하면_교통편이_각_일차_첫_블록에_붙고_regionKey가_채워진다() {
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(
                area(10, 1, 23, "서울", "종로구"),
                area(20, 6, 16, "부산", "해운대구"),
                area(30, 1, 1, "서울", "강남구")));
        stubPlanAndRegions(42, 100);

        ItineraryDraft draft = new ItineraryDraft(
                "d1", "c1", "서울 → 부산 → 서울 2박 3일", new Region(1, null, "서울 → 부산 → 서울"),
                D1, D1.plusDays(2), 2, List.of(), "AI",
                List.of(
                        new Day(1, D1, null, List.of(new Item(1, 10, "경복궁", "관광지", "10:00", 90, "궁궐", null))),
                        new Day(2, D1.plusDays(1), null, List.of(new Item(1, 20, "해운대", "관광지", "12:00", 90, "바다", null))),
                        new Day(3, D1.plusDays(2), null, List.of(new Item(1, 30, "코엑스", "관광지", "13:00", 90, "실내", null)))),
                List.of(), List.of(), null, false, null, null, "TRANSIT", null, null, null,
                List.of(new Region(1, null, "서울"), new Region(6, null, "부산"), new Region(1, null, "서울")),
                List.of(
                        new Move(2, "서울", "부산", "TRAIN", "KTX", "011",
                                "S1", "서울역", "B1", "부산역", "08:00", "10:40", 160, 59800, false, true),
                        new Move(3, "부산", "서울", "TRAIN", "KTX", "022",
                                "B1", "부산역", "S1", "서울역", "09:00", "11:40", 160, 59800, false, true)));

        PlanRequest req = DraftPlanConverter.toRequest(draft, null);
        service.create(member("ssafy"), req);

        ArgumentCaptor<List<PlanTransit>> cap = ArgumentCaptor.forClass(List.class);
        verify(planTransitMapper).insertBatch(anyInt(), cap.capture());
        List<PlanTransit> saved = cap.getValue();
        assertEquals(2, saved.size());

        assertEquals(1, saved.get(0).getToRegionIdx());
        assertEquals(101, saved.get(0).getToRegionId());
        assertEquals("1", saved.get(0).getFromKey());
        assertEquals("6", saved.get(0).getToKey());
        assertNull(saved.get(0).getToDayNo());

        assertEquals(2, saved.get(1).getToRegionIdx());
        assertEquals(102, saved.get(1).getToRegionId());
        assertEquals("6", saved.get(1).getFromKey());
        assertEquals("1", saved.get(1).getToKey());
    }

    @Test
    @SuppressWarnings("unchecked")
    void 도_단위_지역은_시도_구군_형식_키를_채우고_빈_일차_교통편은_버린다() {
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(
                area(10, 37, 12, "전북특별자치도", "전주시"),
                area(30, 38, 13, "전라남도", "여수시")));
        stubPlanAndRegions(43, 200);

        ItineraryDraft draft = new ItineraryDraft(
                "d2", "c2", "전주 → 여수 2박 3일", new Region(37, 12, "전주 → 여수"),
                D1, D1.plusDays(2), 2, List.of(), "AI",
                List.of(
                        new Day(1, D1, null, List.of(new Item(1, 10, "전주한옥마을", "관광지", "10:00", 90, "한옥", null))),
                        new Day(2, D1.plusDays(1), null, List.of()),
                        new Day(3, D1.plusDays(2), null, List.of(new Item(1, 30, "여수해상케이블카", "관광지", "12:00", 90, "바다", null)))),
                List.of(), List.of(), null, false, null, null, "TRANSIT", null, null, null,
                List.of(new Region(37, 12, "전북 전주시"), new Region(37, 12, "전북 전주시"), new Region(38, 13, "전남 여수시")),
                List.of(
                        new Move(2, "전주", "광주", "INTERCITY", null, null, null, null, null, null, null, null, 90, null, true, false),
                        new Move(3, "전주", "여수", "TRANSIT", null, null, null, null, null, null, null, null, 130, null, true, false)));

        PlanRequest req = DraftPlanConverter.toRequest(draft, null);
        service.create(member("ssafy"), req);

        ArgumentCaptor<List<PlanTransit>> cap = ArgumentCaptor.forClass(List.class);
        verify(planTransitMapper).insertBatch(anyInt(), cap.capture());
        List<PlanTransit> saved = cap.getValue();
        assertEquals(1, saved.size());
        assertEquals(1, saved.get(0).getToRegionIdx());
        assertEquals(201, saved.get(0).getToRegionId());
        assertEquals("37-12", saved.get(0).getFromKey());
        assertEquals("38-13", saved.get(0).getToKey());
        assertEquals("TRANSIT", saved.get(0).getMode());
        assertEquals(130, saved.get(0).getMinutes());
        assertNull(saved.get(0).getDepTime());
    }

    @Test
    @SuppressWarnings("unchecked")
    void RoomProposals처럼_변환_뒤_시작일이_바뀌어도_교통편_날짜가_그_일차에_맞춰진다() {
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(
                area(10, 1, 23, "서울", "종로구"),
                area(20, 6, 16, "부산", "해운대구")));
        stubPlanAndRegions(44, 300);

        ItineraryDraft draft = new ItineraryDraft(
                "d3", "c3", "서울 → 부산 1박 2일", new Region(1, null, "서울 → 부산"),
                D1, D1.plusDays(1), 2, List.of(), "AI",
                List.of(
                        new Day(1, D1, null, List.of(new Item(1, 10, "경복궁", "관광지", "10:00", 90, "궁궐", null))),
                        new Day(2, D1.plusDays(1), null, List.of(new Item(1, 20, "해운대", "관광지", "12:00", 90, "바다", null)))),
                List.of(), List.of(), null, false, null, null, "TRANSIT", null, null, null,
                List.of(new Region(1, null, "서울"), new Region(6, null, "부산")),
                List.of(new Move(2, "서울", "부산", "TRAIN", "KTX", "011",
                        "S1", "서울역", "B1", "부산역", "08:00", "10:40", 160, 59800, false, false)));

        // RoomProposals.create 경로: 변환 후 여행방 시작일로 startDate/endDate 를 덮어쓰고 plans.create 를 부른다
        PlanRequest req = DraftPlanConverter.toRequest(draft, null);
        LocalDate roomStart = LocalDate.of(2026, 7, 10);
        req.setStartDate(roomStart);
        req.setEndDate(roomStart.plusDays(1));

        service.create(member("owner"), req);

        ArgumentCaptor<List<PlanTransit>> cap = ArgumentCaptor.forClass(List.class);
        verify(planTransitMapper).insertBatch(anyInt(), cap.capture());
        PlanTransit saved = cap.getValue().get(0);
        assertEquals(301, saved.getToRegionId());
        assertEquals(LocalDateTime.of(2026, 7, 11, 8, 0), saved.getDepTime());
        assertEquals(LocalDateTime.of(2026, 7, 11, 10, 40), saved.getArrTime());
    }

    @Test
    void PlanTransit의_toDayNo는_JSON_직렬화에_노출되지_않는다() {
        PlanTransit t = new PlanTransit();
        t.setToDayNo(2);
        t.setMode("TRAIN");
        var tree = JsonMapper.builder().findAndAddModules().build().valueToTree(t);
        assertFalse(tree.has("toDayNo"));
    }
}
