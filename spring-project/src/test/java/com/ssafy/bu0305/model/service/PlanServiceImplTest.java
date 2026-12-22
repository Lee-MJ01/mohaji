package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.CustomPlace;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PlaceJson;
import com.ssafy.bu0305.model.dto.Plan;
import com.ssafy.bu0305.model.dto.PlanDetail;
import com.ssafy.bu0305.model.dto.PlanItem;
import com.ssafy.bu0305.model.dto.PlanRegion;
import com.ssafy.bu0305.model.dto.PlanRequest;
import com.ssafy.bu0305.model.dto.PlanTransit;
import com.ssafy.bu0305.model.mapper.PlanItemMapper;
import com.ssafy.bu0305.model.mapper.PlanMapper;
import com.ssafy.bu0305.model.mapper.PlanRegionMapper;
import com.ssafy.bu0305.model.mapper.PlanTransitMapper;

@ExtendWith(MockitoExtension.class)
class PlanServiceImplTest {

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

    @Test
    void 좋아요_두_번은_같은_개수를_돌려주고_취소하면_0이다() {
        Member viewer = member("viewer");
        when(planMapper.lockLikeMember("viewer")).thenReturn("viewer");
        when(planMapper.lockPlan(7)).thenReturn(planWithVisibility(7, true));
        when(planMapper.insertLike(7, "viewer")).thenReturn(1, 0);
        when(planMapper.selectLikeCount(7)).thenReturn(1, 1, 0);

        assertEquals(new PlanService.LikeResult(true, 1), service.like(viewer, 7));
        assertEquals(new PlanService.LikeResult(true, 1), service.like(viewer, 7));
        assertEquals(new PlanService.LikeResult(false, 0), service.unlike(viewer, 7));
        verify(planMapper).deleteLike(7, "viewer");
        verify(planMapper, times(3)).updateLikeCount(7);
    }

    @Test
    void 내_계획_비공개_없는_계획은_좋아요를_받지_않는다() {
        Member owner = member("owner");
        when(planMapper.lockLikeMember("owner")).thenReturn("owner");
        when(planMapper.lockPlan(7)).thenReturn(planWithVisibility(7, true));
        when(planMapper.lockPlan(8)).thenReturn(planWithVisibility(8, false));

        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> service.like(owner, 7)).getStatus());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.like(owner, 8)).getStatus());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.like(owner, 9)).getStatus());
        verify(planMapper, never()).insertLike(anyInt(), any());
    }

    @Test
    void 추천에_이미_나온_계획을_빼고_좋아요순_열두_건을_채운다() {
        Plan featured = planWithVisibility(7, true);
        List<Plan> liked = new ArrayList<>();
        liked.add(featured);
        for (int id = 101; id <= 112; id++) {
            liked.add(planWithVisibility(id, true));
        }
        when(planMapper.selectFeatured(12)).thenReturn(List.of(featured));
        when(planMapper.selectMostLiked(13)).thenReturn(liked);

        var actual = service.showcase();
        assertEquals(7, actual.featured().getFirst().planId());
        assertEquals(12, actual.popular().size());
        assertEquals(List.of(101, 102, 103, 104, 105, 106, 107, 108, 109, 110, 111, 112),
                actual.popular().stream().map(p -> p.planId()).toList());
    }

    @Test
    void 좋아요_받은_계획이_추천_계획뿐이면_좋아요순에도_보여_준다() {
        Plan featured = planWithVisibility(7, true);
        when(planMapper.selectFeatured(12)).thenReturn(List.of(featured));
        when(planMapper.selectMostLiked(13)).thenReturn(List.of(featured));

        var actual = service.showcase();
        assertEquals(List.of(7), actual.popular().stream().map(p -> p.planId()).toList());
    }

    @Test
    void 비공개_계획은_추천할_수_없다() {
        when(planMapper.lockPlan(8)).thenReturn(planWithVisibility(8, false));
        var error = assertThrows(ApiException.class, () -> service.setFeatured(member("admin"), 8, true, null));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        assertEquals("공개된 계획만 추천할 수 있어요.", error.getMessage());
        verify(planMapper, never()).updateFeatured(anyInt(), anyBoolean(), any());
    }

    private static Plan planWithVisibility(int id, boolean visible) {
        Plan plan = new Plan();
        plan.setPlanId(id);
        plan.setUserId("owner");
        plan.setIsPublic(visible);
        return plan;
    }

    private Member member(String id) {
        Member m = new Member();
        m.setUserId(id);
        m.setRole("USER");
        return m;
    }

    private PlanItem item(int day, int no) {
        PlanItem it = new PlanItem();
        it.setDayNo(day);
        it.setSeq(99);
        it.setAttractionNo(no);
        return it;
    }

    private PlanItem item(int day, int no, int regionIdx) {
        PlanItem it = item(day, no);
        it.setRegionIdx(regionIdx);
        return it;
    }

    /** DB 에서 읽은 장소 (서울 1 / 부산 6) */
    private PlanItem stored(int day, int areaCode, int gugun, Integer regionId) {
        PlanItem it = item(day, 900 + gugun);
        it.setAreaCode(areaCode);
        it.setSiGunGuCode(gugun);
        it.setSidoName(areaCode == 1 ? "서울" : "부산");
        it.setRegionId(regionId);
        return it;
    }

    /** 관광지 no 의 지역 (selectAreas 결과 한 줄) */
    private Attraction area(int no, int areaCode, Integer gugun) {
        Attraction a = new Attraction();
        a.setNo(no);
        a.setAreaCode(areaCode);
        a.setSiGunGuCode(gugun);
        a.setSidoName(areaCode == 1 ? "서울" : areaCode == 6 ? "부산" : "경상북도");
        a.setGugunName(gugun == null ? null : "구군" + gugun);
        return a;
    }

    private PlanRegion region(int day, int sido, Integer gugun) {
        PlanRegion r = new PlanRegion();
        r.setDayNo(day);
        r.setSidoCode(sido);
        r.setGugunCode(gugun);
        return r;
    }

    private PlanRequest request(LocalDate start, LocalDate end, PlanItem... items) {
        PlanRequest r = new PlanRequest();
        r.setTitle("서울 여행");
        r.setStartDate(start);
        r.setEndDate(end);
        r.setItems(new ArrayList<>(List.of(items)));
        return r;
    }

    private Plan plan(int id, String owner, boolean isPublic) {
        Plan p = new Plan();
        p.setPlanId(id);
        p.setUserId(owner);
        p.setIsPublic(isPublic);
        p.setStartDate(LocalDate.of(2026, 12, 20));
        p.setEndDate(LocalDate.of(2026, 12, 22));
        return p;
    }

    private void stubInsert(int planId) {
        when(planMapper.insert(any())).thenAnswer(inv -> {
            ((Plan) inv.getArgument(0)).setPlanId(planId);
            return 1;
        });
    }

    @SuppressWarnings("unchecked")
    private List<PlanItem> savedItems() {
        ArgumentCaptor<List<PlanItem>> captor = ArgumentCaptor.forClass(List.class);
        verify(planItemMapper).insertBatch(anyInt(), captor.capture());
        return captor.getValue();
    }

    private List<PlanRegion> savedRegions(int count) {
        ArgumentCaptor<PlanRegion> captor = ArgumentCaptor.forClass(PlanRegion.class);
        verify(planRegionMapper, times(count)).insert(captor.capture());
        return captor.getAllValues();
    }

    private void assertBadRequest(PlanRequest req, String message) {
        ApiException e = assertThrows(ApiException.class, () -> service.create(member("ssafy"), req));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals(message, e.getMessage());
    }

    @Test
    void 도착일이_출발일보다_빠르면_400() {
        assertBadRequest(request(LocalDate.of(2026, 12, 22), LocalDate.of(2026, 12, 20)), "도착일이 출발일보다 빨라요.");
    }

    @Test
    void 기간이_31일이면_400_30일은_통과() {
        assertBadRequest(request(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)), "여행 기간은 30일까지예요.");

        stubInsert(5);
        service.create(member("ssafy"), request(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 30)));
        verify(planMapper).insert(any());
    }

    @Test
    void 없는_관광지가_있으면_400() {
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(area(10, 1, 3))); // 요청은 2곳
        PlanRequest req = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 22), item(1, 10), item(1, 11));

        assertBadRequest(req, "없는 관광지가 있어요.");
    }

    @Test
    void 체류_시간은_0에서_24시간() {
        PlanItem it = item(1, 10);
        it.setStayMinutes(1441);
        assertBadRequest(request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 21), it), "체류 시간은 0~24시간이에요.");
    }

    @Test
    void Day_출발_시각은_HHmm_기간보다_길면_뒤를_자른다() {
        PlanRequest bad = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 21));
        bad.setDayStarts(new ArrayList<>(List.of("10:00", "25:00")));
        assertBadRequest(bad, "Day 출발 시각을 확인해 주세요 (HH:mm).");

        stubInsert(7);
        PlanRequest ok = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 21));
        ok.setDayStarts(new ArrayList<>(java.util.Arrays.asList("10:00", null, "08:00")));
        service.create(member("ssafy"), ok);
        ArgumentCaptor<Plan> captor = ArgumentCaptor.forClass(Plan.class);
        verify(planMapper).insert(captor.capture());
        assertEquals("10:00", captor.getValue().getDayStartsCsv()); // 2일 여행 : 셋째 값은 잘리고, 끝의 빈 칸도 자른다
        assertEquals(java.util.Arrays.asList("10:00"), captor.getValue().getDayStarts());
    }

    @Test
    void 교통편_좌표는_국내_범위() {
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(area(10, 1, 1), area(11, 6, 1)));
        PlanRequest req = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 21), item(1, 10, 0), item(1, 11, 1));
        req.setRegions(new ArrayList<>(List.of(region(1, 1, null), region(1, 6, null))));
        PlanTransit t = transit(1, "TRAIN");
        t.setFromLat(0.0);
        t.setFromLng(0.0);
        req.getTransits().add(t);
        assertBadRequest(req, "교통편 요금·시간을 확인해 주세요.");
    }

    @Test
    void 일차가_기간을_벗어나면_400() {
        assertBadRequest(request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 21), item(3, 10)),
                "일정 일차가 여행 기간을 벗어났어요.");
    }

    @Test
    void seq는_서버가_Day별로_1부터_다시_매긴다() {
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(area(10, 1, 3), area(11, 1, 5), area(12, 1, 7)));
        stubInsert(7);
        PlanRequest req = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 22),
                item(2, 10), item(1, 11), item(2, 12));

        service.create(member("ssafy"), req);

        List<PlanItem> saved = savedItems(); // 블록(Day) 순서로 늘어놓는다
        assertEquals(List.of(11, 10, 12), saved.stream().map(PlanItem::getAttractionNo).toList());
        assertEquals(List.of(1, 1, 2), saved.stream().map(PlanItem::getSeq).toList());
    }

    @Test
    void 블록이_없으면_같은_Day의_연속한_같은_지역끼리_묶는다() {
        // 서울 두 곳(구가 달라도 시 단위) → 부산 → 다시 서울, 다음 날 경북 경주(35-2)
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(
                List.of(area(10, 1, 3), area(11, 1, 9), area(12, 6, 1), area(13, 1, 2), area(14, 35, 2)));
        stubInsert(8);
        PlanRequest req = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 21),
                item(1, 10), item(1, 11), item(1, 12), item(1, 13), item(2, 14));

        service.create(member("ssafy"), req);

        List<PlanRegion> regions = savedRegions(4);
        assertEquals(List.of(1, 6, 1, 35), regions.stream().map(PlanRegion::getSidoCode).toList());
        assertNull(regions.get(0).getGugunCode());          // 시 단위는 구군 없음
        assertEquals(2, regions.get(3).getGugunCode());     // 도는 시·군 단위
        assertEquals(List.of(1, 2, 3, 1), regions.stream().map(PlanRegion::getSeq).toList());
        assertEquals(List.of(0, 0, 1, 2, 3), savedItems().stream().map(PlanItem::getRegionIdx).toList());
    }

    @Test
    void 저장할_때_장소는_블록의_regionId를_참조한다() {
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(area(10, 6, 1), area(11, 1, 1)));
        stubInsert(9);
        int[] next = { 100 };
        when(planRegionMapper.insert(any())).thenAnswer(inv -> {
            ((PlanRegion) inv.getArgument(0)).setRegionId(next[0]++);
            return 1;
        });
        // Day 2 블록을 먼저 보내도 Day 순으로 정렬해 저장한다
        PlanRequest req = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 21), item(2, 10, 0), item(1, 11, 1));
        req.setRegions(new ArrayList<>(List.of(region(2, 6, null), region(1, 1, 5))));

        service.create(member("ssafy"), req);

        List<PlanRegion> regions = savedRegions(2);
        assertEquals(List.of(1, 2), regions.stream().map(PlanRegion::getDayNo).toList());
        assertNull(regions.get(0).getGugunCode()); // 서울 블록의 구군 코드는 버린다
        List<PlanItem> saved = savedItems();
        assertEquals(List.of(11, 10), saved.stream().map(PlanItem::getAttractionNo).toList());
        assertEquals(List.of(100, 101), saved.stream().map(PlanItem::getRegionId).toList());
    }

    @Test
    void 블록과_다른_지역의_장소면_400() {
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(area(10, 6, 1)));
        PlanRequest req = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 21), item(1, 10, 0));
        req.setRegions(new ArrayList<>(List.of(region(1, 1, null))));

        assertBadRequest(req, "지역 블록과 다른 지역의 장소가 있어요.");
    }

    @Test
    void 장소와_블록의_Day가_다르거나_블록이_없으면_400() {
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(area(10, 1, 1)));
        PlanRequest req = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 21), item(2, 10, 0));
        req.setRegions(new ArrayList<>(List.of(region(1, 1, null))));
        assertBadRequest(req, "장소의 지역 블록을 확인해 주세요.");

        PlanRequest req2 = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 21), item(1, 10, 3));
        req2.setRegions(new ArrayList<>(List.of(region(1, 1, null))));
        assertBadRequest(req2, "장소의 지역 블록을 확인해 주세요.");
    }

    @Test
    void 이동_수단이_잘못되면_400_없으면_TRANSIT() {
        PlanRequest bad = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 21));
        bad.setDefaultMode("BIKE");
        assertBadRequest(bad, "이동 수단을 확인해 주세요.");

        stubInsert(3);
        PlanRequest ok = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 21));
        ok.setRegions(new ArrayList<>(List.of(region(1, 1, null)))); // 빈 블록도 저장한다
        service.create(member("ssafy"), ok);

        ArgumentCaptor<Plan> captor = ArgumentCaptor.forClass(Plan.class);
        verify(planMapper).insert(captor.capture());
        assertEquals("TRANSIT", captor.getValue().getDefaultMode());
        assertEquals(true, captor.getValue().getAutoWalk());
        savedRegions(1);
    }

    @Test
    void 조회할_때_저장된_블록이_없으면_장소를_묶어_돌려준다() {
        when(planMapper.selectById(4)).thenReturn(plan(4, "ssafy", true));
        when(planItemMapper.selectByPlan(4)).thenReturn(List.of(stored(1, 1, 3, null), stored(1, 6, 1, null)));
        when(planRegionMapper.selectByPlan(4)).thenReturn(List.of());

        PlanDetail d = service.get(4, null);

        assertEquals(List.of("서울", "부산"), d.getRegions().stream().map(PlanRegion::getName).toList());
        assertEquals(List.of(0, 1), d.getItems().stream().map(PlanItem::getRegionIdx).toList());
    }

    @Test
    void 조회할_때_저장된_블록이_있으면_regionId로_잇는다() {
        when(planMapper.selectById(5)).thenReturn(plan(5, "ssafy", true));
        PlanRegion r1 = region(1, 1, null);
        r1.setRegionId(30);
        PlanRegion r2 = region(1, 1, null); // 같은 지역에 다시 돌아온 블록
        r2.setRegionId(31);
        when(planRegionMapper.selectByPlan(5)).thenReturn(List.of(r1, r2));
        when(planItemMapper.selectByPlan(5)).thenReturn(List.of(stored(1, 1, 3, 31), stored(1, 1, 4, 30)));

        PlanDetail d = service.get(5, null);

        assertEquals(2, d.getRegions().size());
        assertEquals(List.of(1, 0), d.getItems().stream().map(PlanItem::getRegionIdx).toList());
    }

    @Test
    void 계획에_담기는_마지막_블록이_같은_지역이면_이어_붙이고_아니면_새_블록() {
        when(planMapper.lockPlan(6)).thenReturn(plan(6, "ssafy", false));
        when(planMapper.selectById(6)).thenReturn(plan(6, "ssafy", false)); // 3일 계획
        when(planItemMapper.selectByPlan(6)).thenReturn(new ArrayList<>(List.of(stored(3, 1, 3, null))));
        when(planRegionMapper.selectByPlan(6)).thenReturn(List.of());
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(area(50, 6, 2)));

        service.addItem(member("ssafy"), 6, 50); // 서울 블록 뒤에 부산 → 새 블록
        var ordered = org.mockito.Mockito.inOrder(planMapper, planItemMapper);
        ordered.verify(planMapper).lockPlan(6);
        ordered.verify(planMapper).selectById(6);
        ordered.verify(planItemMapper).selectByPlan(6);

        List<PlanRegion> regions = savedRegions(2);
        assertEquals(List.of(1, 6), regions.stream().map(PlanRegion::getSidoCode).toList());
        assertEquals(List.of(1, 2), regions.stream().map(PlanRegion::getSeq).toList());
        List<PlanItem> saved = savedItems();
        assertEquals(List.of(3, 3), saved.stream().map(PlanItem::getDayNo).toList());
        assertEquals(List.of(1, 2), saved.stream().map(PlanItem::getSeq).toList());
        verify(planItemMapper).deleteByPlan(6);
        verify(planRegionMapper).deleteByPlan(6);
    }

    @Test
    void 계획에_담기는_같은_지역이면_마지막_블록에_이어_붙인다() {
        when(planMapper.lockPlan(6)).thenReturn(plan(6, "ssafy", false));
        when(planMapper.selectById(6)).thenReturn(plan(6, "ssafy", false));
        when(planItemMapper.selectByPlan(6)).thenReturn(new ArrayList<>(List.of(stored(3, 1, 3, null))));
        when(planRegionMapper.selectByPlan(6)).thenReturn(List.of());
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(area(51, 1, 20))); // 서울 다른 구

        service.addItem(member("ssafy"), 6, 51);

        savedRegions(1);
        assertEquals(List.of(0, 0), savedItems().stream().map(PlanItem::getRegionIdx).toList());
    }

    private PlanTransit transit(int toIdx, String mode) {
        PlanTransit t = new PlanTransit();
        t.setToRegionIdx(toIdx);
        t.setMode(mode);
        t.setFare(59800);
        return t;
    }

    @Test
    @SuppressWarnings("unchecked")
    void 교통편은_도착_블록의_regionId로_저장되고_블록이_정렬되면_위치도_따라간다() {
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(area(10, 1, 1), area(11, 6, 1)));
        stubInsert(9);
        int[] next = { 100 };
        when(planRegionMapper.insert(any())).thenAnswer(inv -> {
            ((PlanRegion) inv.getArgument(0)).setRegionId(next[0]++);
            return 1;
        });
        // 요청 : [Day2 부산, Day1 서울] + 부산(위치 0)으로 가는 KTX → 정렬 후 부산은 위치 1, regionId 101
        PlanRequest req = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 21), item(2, 11, 0), item(1, 10, 1));
        req.setRegions(new ArrayList<>(List.of(region(2, 6, null), region(1, 1, null))));
        req.getTransits().add(transit(0, "TRAIN"));
        assertBadRequest(req, "교통편의 도착 지역을 확인해 주세요."); // 위치 0 은 첫 블록이 아니어야 한다 (요청 기준)

        PlanRequest ok = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 21), item(1, 10, 0), item(2, 11, 1));
        ok.setRegions(new ArrayList<>(List.of(region(1, 1, null), region(2, 6, null))));
        ok.getTransits().add(transit(1, "TRAIN"));
        service.create(member("ssafy"), ok);

        ArgumentCaptor<List<PlanTransit>> captor = ArgumentCaptor.forClass(List.class);
        verify(planTransitMapper).insertBatch(anyInt(), captor.capture());
        assertEquals(101, captor.getValue().get(0).getToRegionId());
    }

    @Test
    void 교통편_검증_같은_블록_두_번_잘못된_수단() {
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(area(10, 1, 1), area(11, 6, 1)));
        PlanRequest dup = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 21), item(1, 10, 0), item(1, 11, 1));
        dup.setRegions(new ArrayList<>(List.of(region(1, 1, null), region(1, 6, null))));
        dup.getTransits().addAll(List.of(transit(1, "TRAIN"), transit(1, "AIR")));
        assertBadRequest(dup, "교통편의 도착 지역을 확인해 주세요.");

        PlanRequest ship = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 21), item(1, 10, 0), item(1, 11, 1));
        ship.setRegions(new ArrayList<>(List.of(region(1, 1, null), region(1, 6, null))));
        ship.getTransits().add(transit(1, "SHIP"));
        assertBadRequest(ship, "교통 수단을 확인해 주세요.");
    }

    @Test
    void 조회할_때_교통편은_도착_블록_위치로_돌려준다() {
        when(planMapper.selectById(5)).thenReturn(plan(5, "ssafy", true));
        PlanRegion r1 = region(1, 1, null);
        r1.setRegionId(30);
        PlanRegion r2 = region(1, 6, null);
        r2.setRegionId(31);
        when(planRegionMapper.selectByPlan(5)).thenReturn(List.of(r1, r2));
        when(planItemMapper.selectByPlan(5)).thenReturn(List.of(stored(1, 1, 3, 30), stored(1, 6, 1, 31)));
        PlanTransit t = transit(0, "TRAIN");
        t.setToRegionIdx(null);
        t.setToRegionId(31);
        PlanTransit orphan = transit(0, "AIR");
        orphan.setToRegionId(99); // 없는 블록 → 뺀다
        when(planTransitMapper.selectByPlan(5)).thenReturn(List.of(t, orphan));

        PlanDetail d = service.get(5, null);

        assertEquals(1, d.getTransits().size());
        assertEquals(1, d.getTransits().get(0).getToRegionIdx());
    }

    @Test
    void 화면이_보낸_uid는_그대로_없으면_서버가_만든다() {
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(area(10, 1, 1), area(11, 1, 2)));
        stubInsert(20);
        PlanItem a = item(1, 10, 0);
        a.setUid("1a2b3c4d-0000-0000-0000-000000000001");
        PlanItem b = item(1, 11, 0); // uid 없음
        PlanRequest req = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 20), a, b);
        PlanRegion r = region(1, 1, null);
        r.setUid("8f0c0000-0000-0000-0000-000000000001");
        req.setRegions(new ArrayList<>(List.of(r)));

        service.create(member("ssafy"), req);

        List<PlanItem> saved = savedItems();
        assertEquals("1a2b3c4d-0000-0000-0000-000000000001", saved.get(0).getUid());
        assertEquals(36, saved.get(1).getUid().length());
        assertEquals("8f0c0000-0000-0000-0000-000000000001", savedRegions(1).get(0).getUid());
    }

    @Test
    void uid가_겹치거나_형식이_틀리면_400() {
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(area(10, 1, 1), area(11, 1, 2)));
        PlanItem a = item(1, 10);
        a.setUid("same");
        PlanItem b = item(1, 11);
        b.setUid("same");
        assertBadRequest(request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 20), a, b), "장소 ID 가 겹쳐요.");

        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(area(10, 1, 1)));
        PlanItem c = item(1, 10);
        c.setUid("<script>");
        assertBadRequest(request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 20), c), "장소 ID 형식을 확인해 주세요.");
    }

    @Test
    void 수정해도_uid는_유지된다() {
        when(planMapper.lockPlan(6)).thenReturn(plan(6, "ssafy", false));
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(area(10, 1, 1)));
        PlanItem a = item(1, 10);
        a.setUid("keep-me");
        service.update(member("ssafy"), 6, request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 20), a));

        assertEquals("keep-me", savedItems().get(0).getUid());
        verify(planItemMapper).deleteByPlan(6);
    }

    @Test
    void 계획_복사는_블록_장소_교통편_고른경로까지_새_uid로() {
        Plan src = plan(7, "traveler1", true);
        src.setTitle("부산 여행");
        src.setDefaultMode("CAR");
        when(planMapper.selectById(7)).thenReturn(src);
        PlanRegion r1 = region(1, 1, null);
        r1.setRegionId(70);
        r1.setUid("r1");
        PlanRegion r2 = region(1, 6, null);
        r2.setRegionId(71);
        r2.setUid("r2");
        when(planRegionMapper.selectByPlan(7)).thenReturn(List.of(r1, r2));
        PlanItem i1 = stored(1, 1, 3, 70);
        i1.setUid("i1");
        PlanItem i2 = stored(1, 6, 1, 71);
        i2.setUid("i2");
        i2.setStayMinutes(45);
        i2.setLegChoice("{\"mode\":\"WALK\"}");
        when(planItemMapper.selectByPlan(7)).thenReturn(List.of(i1, i2));
        PlanTransit t = transit(0, "TRAIN");
        t.setToRegionIdx(null);
        t.setToRegionId(71);
        t.setInChoice("{\"mode\":\"CAR\"}");
        when(planTransitMapper.selectByPlan(7)).thenReturn(List.of(t));
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(area(903, 1, 3), area(901, 6, 1)));
        stubInsert(99);

        int id = service.copy(member("ssafy"), 7, null); // 공개 계획이라 남의 것도 복사 가능

        assertEquals(99, id);
        ArgumentCaptor<Plan> plan = ArgumentCaptor.forClass(Plan.class);
        verify(planMapper).insert(plan.capture());
        assertEquals("부산 여행 (복사)", plan.getValue().getTitle());
        assertEquals("ssafy", plan.getValue().getUserId());
        assertEquals(false, plan.getValue().getIsPublic());
        assertEquals("CAR", plan.getValue().getDefaultMode());
        List<PlanRegion> regions = savedRegions(2);
        assertEquals(List.of(1, 6), regions.stream().map(PlanRegion::getSidoCode).toList());
        assertTrue(regions.stream().noneMatch(x -> "r1".equals(x.getUid()) || "r2".equals(x.getUid()))); // uid 는 새로
        List<PlanItem> items = savedItems();
        assertEquals(45, items.get(1).getStayMinutes());
        assertEquals("{\"mode\":\"WALK\"}", items.get(1).getLegChoice());
        assertTrue(items.stream().noneMatch(x -> "i1".equals(x.getUid())));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PlanTransit>> tr = ArgumentCaptor.forClass(List.class);
        verify(planTransitMapper).insertBatch(anyInt(), tr.capture());
        assertEquals(1, tr.getValue().get(0).getToRegionIdx());
        assertEquals("{\"mode\":\"CAR\"}", tr.getValue().get(0).getInChoice());
    }

    @Test
    void 비공개_남의_계획은_복사할_수_없다() {
        when(planMapper.selectById(8)).thenReturn(plan(8, "traveler1", false));
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.copy(member("ssafy"), 8, "x")).getStatus());
    }

    @Test
    void 타인의_계획을_수정하면_403() {
        when(planMapper.lockPlan(1)).thenReturn(plan(1, "ssafy", true));

        ApiException e = assertThrows(ApiException.class, () -> service.update(member("traveler1"), 1,
                request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 22))));

        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
    }

    @Test
    void 비공개_계획은_없는_계획과_같이_보이고_소유자는_조회할_수_있다() {
        when(planMapper.selectById(2)).thenReturn(plan(2, "ssafy", false));

        ApiException e = assertThrows(ApiException.class, () -> service.get(2, member("traveler1")));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatus());
        assertEquals(assertThrows(ApiException.class, () -> service.get(99, null)).getMessage(), e.getMessage());
        assertThrows(ApiException.class, () -> service.get(2, null));

        assertEquals(true, service.get(2, member("ssafy")).isMine());
    }

    @Test
    void 비공개_계획은_관리자라도_사용자_API로는_404() {
        when(planMapper.selectById(2)).thenReturn(plan(2, "ssafy", false));
        Member admin = member("admin");
        admin.setRole("ADMIN");

        ApiException e = assertThrows(ApiException.class, () -> service.get(2, admin));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatus());
    }

    @Test
    void 공개_계획은_비로그인도_조회할_수_있다() {
        when(planMapper.selectById(3)).thenReturn(plan(3, "ssafy", true));

        assertEquals(false, service.get(3, null).isMine());
    }

    @Test
    void 없는_계획은_404() {
        when(planMapper.selectById(anyInt())).thenReturn(null);

        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.get(9, null)).getStatus());
    }

    // ------------------------------------------------------------------ 직접 고른 위치 (17_custom_places.sql)

    private PlanItem custom(int day, String name, int sido, Integer gugun, String kind) {
        PlanItem it = new PlanItem();
        it.setDayNo(day);
        it.setPlace(new CustomPlace(name, "경북 경주시 어딘가", 35.83, 129.21, sido, gugun, kind, "12345"));
        return it;
    }

    private Attraction regionName(int sido, Integer gugun, String gugunName) {
        Attraction a = new Attraction();
        a.setAreaCode(sido);
        a.setSidoName("경상북도");
        a.setSiGunGuCode(gugunName == null ? null : gugun);
        a.setGugunName(gugunName);
        return a;
    }

    @Test
    void 직접_고른_위치는_place의_지역으로_관광지와_같은_블록에_묶여_저장된다() {
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(area(77, 35, 2)));
        when(planItemMapper.selectRegionName(35, 2)).thenReturn(regionName(35, 2, "경주시"));
        stubInsert(3);
        PlanRequest req = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 20),
                item(1, 77), custom(1, "  경주 OO호텔 ", 35, 2, "HOTEL"));

        service.create(member("ssafy"), req);

        List<PlanRegion> regions = savedRegions(1);
        assertEquals(35, regions.get(0).getSidoCode());
        assertEquals(2, regions.get(0).getGugunCode());
        List<PlanItem> saved = savedItems();
        PlanItem hotel = saved.get(1);
        assertNull(hotel.getAttractionNo());
        assertEquals("경주 OO호텔", hotel.getPlace().getName()); // 앞뒤 공백 정리
        assertEquals(32, hotel.getContentTypeId()); // 숙소 = 관광지 숙박과 같게
        assertEquals("경주시", hotel.getGugunName());
    }

    @Test
    void 관광지와_직접_위치가_둘_다거나_둘_다_없으면_400() {
        PlanItem both = custom(1, "a", 35, 2, null);
        both.setAttractionNo(10);
        assertBadRequest(request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 20), both), "장소는 관광지 또는 직접 고른 위치 중 하나여야 해요.");
        PlanItem none = new PlanItem();
        none.setDayNo(1);
        assertBadRequest(request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 20), none), "장소는 관광지 또는 직접 고른 위치 중 하나여야 해요.");
    }

    @Test
    void 직접_위치_검증_이름_좌표_종류_카카오번호() {
        LocalDate d = LocalDate.of(2026, 12, 20);
        assertBadRequest(request(d, d, custom(1, "  ", 35, 2, null)), "위치 이름은 1~100자예요.");
        assertBadRequest(request(d, d, custom(1, "a".repeat(101), 35, 2, null)), "위치 이름은 1~100자예요.");
        PlanItem far = custom(1, "a", 35, 2, null);
        far.getPlace().setLat(48.0);
        assertBadRequest(request(d, d, far), "위치 좌표를 확인해 주세요.");
        assertBadRequest(request(d, d, custom(1, "a", 35, 2, "HOME")), "위치 종류를 확인해 주세요.");
        PlanItem badId = custom(1, "a", 35, 2, null);
        badId.getPlace().setKakaoId("12a");
        assertBadRequest(request(d, d, badId), "카카오 장소 번호를 확인해 주세요.");
    }

    @Test
    void 없는_시도나_구군의_직접_위치면_400() {
        LocalDate d = LocalDate.of(2026, 12, 20);
        when(planItemMapper.selectRegionName(99, null)).thenReturn(null);
        assertBadRequest(request(d, d, custom(1, "a", 99, null, null)), "위치의 지역을 확인해 주세요.");
        when(planItemMapper.selectRegionName(35, 999)).thenReturn(regionName(35, 999, null));
        assertBadRequest(request(d, d, custom(1, "a", 35, 999, null)), "위치의 지역을 확인해 주세요.");
    }

    @Test
    void 계획_복사는_직접_고른_위치도_따로_복사한다() {
        when(planMapper.selectById(7)).thenReturn(plan(7, "ssafy", false));
        PlanRegion r1 = region(1, 35, 2);
        r1.setRegionId(70);
        when(planRegionMapper.selectByPlan(7)).thenReturn(List.of(r1));
        PlanItem it = custom(1, "경주 OO호텔", 35, 2, "HOTEL");
        it.setRegionId(70);
        it.setAreaCode(35);
        it.setSiGunGuCode(2);
        when(planItemMapper.selectByPlan(7)).thenReturn(List.of(it));
        when(planItemMapper.selectRegionName(35, 2)).thenReturn(regionName(35, 2, "경주시"));
        stubInsert(99);

        service.copy(member("ssafy"), 7, null);

        PlanItem copied = savedItems().get(0);
        assertEquals("경주 OO호텔", copied.getPlace().getName());
        assertEquals("HOTEL", copied.getPlace().getKind());
        assertTrue(copied.getPlace() != it.getPlace()); // 같은 객체를 나눠 쓰지 않는다
    }

    // ------------------------------------------------------------------ 출발지·귀가지 (18_plan_endpoints.sql)

    private CustomPlace home(String name) {
        return new CustomPlace(name, "서울 용산구 한강대로 405", 37.5547, 126.9707, 1, 21, "PLACE", "8152323");
    }

    private Attraction seoul() {
        Attraction a = new Attraction();
        a.setAreaCode(1);
        a.setSidoName("서울");
        a.setSiGunGuCode(21);
        a.setGugunName("용산구");
        return a;
    }

    @Test
    @SuppressWarnings("unchecked")
    void 출발지가_있으면_첫_블록_교통편과_귀가_교통편을_저장한다() {
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(area(11, 6, 1)));
        when(planItemMapper.selectRegionName(1, 21)).thenReturn(seoul());
        stubInsert(9);
        when(planRegionMapper.insert(any())).thenAnswer(inv -> {
            ((PlanRegion) inv.getArgument(0)).setRegionId(100);
            return 1;
        });
        PlanRequest req = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 20), item(1, 11, 0));
        req.setRegions(new ArrayList<>(List.of(region(1, 6, null))));
        req.setOrigin(home(" 서울역 "));
        req.getTransits().add(transit(0, "TRAIN")); // 출발지 → 첫 블록(부산)
        req.setReturnTransit(transit(5, "TRAIN")); // 위치는 무시

        service.create(member("ssafy"), req);

        ArgumentCaptor<Plan> plan = ArgumentCaptor.forClass(Plan.class);
        verify(planMapper).insert(plan.capture());
        assertEquals("SAME", plan.getValue().getReturnMode()); // 기본 = 출발지로 돌아옴
        assertEquals("서울역", plan.getValue().getOrigin().getName());
        assertEquals("HOME", plan.getValue().getOrigin().getKind());
        assertEquals("서울", plan.getValue().getOrigin().getSidoName()); // 이름은 DB 값으로 채운다
        assertEquals("용산구", plan.getValue().getOrigin().getGugunName());
        ArgumentCaptor<List<PlanTransit>> rows = ArgumentCaptor.forClass(List.class);
        verify(planTransitMapper).insertBatch(anyInt(), rows.capture());
        assertEquals(2, rows.getValue().size());
        assertEquals(100, rows.getValue().get(0).getToRegionId());
        assertNull(rows.getValue().get(1).getToRegionId()); // 귀가 = 도착 블록 없음
    }

    @Test
    void 출발지_귀가지_검증() {
        LocalDate d = LocalDate.of(2026, 12, 20);
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(area(11, 6, 1)));

        PlanRequest noOrigin = request(d, d, item(1, 11, 0));
        noOrigin.setRegions(new ArrayList<>(List.of(region(1, 6, null))));
        noOrigin.getTransits().add(transit(0, "TRAIN"));
        assertBadRequest(noOrigin, "교통편의 도착 지역을 확인해 주세요."); // 출발지가 없으면 첫 블록 교통편 불가

        PlanRequest noReturn = request(d, d, item(1, 11, 0));
        noReturn.setReturnTransit(transit(0, "TRAIN"));
        assertBadRequest(noReturn, "귀가지가 없으면 귀가 교통편을 넣을 수 없어요."); // SAME 인데 출발지 없음

        PlanRequest badMode = request(d, d);
        badMode.setReturnMode("BACK");
        assertBadRequest(badMode, "귀가 방식을 확인해 주세요.");

        PlanRequest place = request(d, d);
        place.setReturnMode("PLACE");
        assertBadRequest(place, "귀가지를 골라 주세요.");

        PlanRequest far = request(d, d);
        CustomPlace p = home("집");
        p.setLat(10.0);
        far.setOrigin(p);
        assertBadRequest(far, "위치 좌표를 확인해 주세요.");
    }

    @Test
    void 편도면_귀가지는_버린다() {
        stubInsert(3);
        PlanRequest req = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 20));
        req.setReturnMode("NONE");
        req.setReturnTo(home("집"));
        service.create(member("ssafy"), req);
        ArgumentCaptor<Plan> plan = ArgumentCaptor.forClass(Plan.class);
        verify(planMapper).insert(plan.capture());
        assertNull(plan.getValue().getReturnTo());
        assertEquals("NONE", plan.getValue().getReturnMode());
    }

    @Test
    void 귀가_구간_이동_방법을_저장하고_돌아올_곳이_없으면_버린다() {
        when(planItemMapper.selectRegionName(1, 21)).thenReturn(seoul());
        stubInsert(4);
        LocalDate d = LocalDate.of(2026, 12, 20);
        PlanRequest req = request(d, d);
        req.setOrigin(home("집"));
        req.setReturnLegMode("WALK");
        req.setReturnLegChoice("{\"ft\":\"a>b\",\"mode\":\"WALK\"}");
        service.create(member("ssafy"), req);
        ArgumentCaptor<Plan> plan = ArgumentCaptor.forClass(Plan.class);
        verify(planMapper).insert(plan.capture());
        assertEquals("WALK", plan.getValue().getReturnLegMode());
        assertNotNull(plan.getValue().getReturnLegChoice());

        PlanRequest oneWay = request(d, d); // 출발지 없음 + 출발지로 = 돌아올 곳 없음
        oneWay.setReturnLegMode("CAR");
        oneWay.setReturnLegChoice("{}");
        service.create(member("ssafy"), oneWay);
        verify(planMapper, times(2)).insert(plan.capture());
        assertNull(plan.getValue().getReturnLegMode());
        assertNull(plan.getValue().getReturnLegChoice());

        PlanRequest bad = request(d, d);
        bad.setOrigin(home("집"));
        bad.setReturnLegMode("BIKE");
        assertBadRequest(bad, "이동 수단을 확인해 주세요.");
    }

    @Test
    void 조회하면_귀가_교통편은_따로_돌려준다() {
        Plan p = plan(7, "ssafy", false);
        when(planMapper.selectById(7)).thenReturn(p);
        PlanRegion r1 = region(1, 6, null);
        r1.setRegionId(70);
        when(planRegionMapper.selectByPlan(7)).thenReturn(List.of(r1));
        when(planItemMapper.selectByPlan(7)).thenReturn(List.of(stored(1, 6, 1, 70)));
        PlanTransit to = transit(0, "TRAIN");
        to.setToRegionIdx(null);
        to.setToRegionId(70);
        PlanTransit back = transit(0, "EXPRESS");
        back.setToRegionIdx(null);
        when(planTransitMapper.selectByPlan(7)).thenReturn(List.of(to, back));

        PlanDetail detail = service.get(7, member("ssafy"));

        assertEquals(1, detail.getTransits().size());
        assertEquals(0, detail.getTransits().get(0).getToRegionIdx());
        assertEquals("EXPRESS", detail.getReturnTransit().getMode());
    }

    /** 출발지·첫 블록 교통편(출발지 → 역)·첫 장소 고른 경로·귀가 교통편이 있는 남의 공개 계획 */
    private void stubOthersPlanWithHome() {
        Plan src = plan(7, "traveler1", true);
        src.setOriginJson(PlaceJson.write(home("우리 집")));
        src.setReturnMode("SAME");
        src.setReturnLegMode("WALK");
        src.setReturnLegChoice("{\"ft\":\"37.5,127.0>37.55470,126.97070\"}"); // 귀가지 좌표가 들어 있다
        when(planMapper.selectById(7)).thenReturn(src);
        PlanRegion r1 = region(1, 1, null);
        r1.setRegionId(70);
        PlanRegion r2 = region(1, 6, null);
        r2.setRegionId(71);
        when(planRegionMapper.selectByPlan(7)).thenReturn(List.of(r1, r2));
        PlanItem i1 = stored(1, 1, 3, 70);
        i1.setLegChoice("{\"ft\":\"37.55470,126.97070>37.5,127.0\"}");
        when(planItemMapper.selectByPlan(7)).thenReturn(List.of(i1, stored(1, 6, 1, 71)));
        PlanTransit toFirst = transit(0, "TRAIN");
        toFirst.setToRegionIdx(null);
        toFirst.setToRegionId(70);
        PlanTransit toSecond = transit(0, "EXPRESS");
        toSecond.setToRegionIdx(null);
        toSecond.setToRegionId(71);
        PlanTransit back = transit(0, "AIR");
        back.setToRegionIdx(null);
        when(planTransitMapper.selectByPlan(7)).thenReturn(List.of(toFirst, toSecond, back));
    }

    @Test
    void 남의_공개_계획_경비는_출발지_귀가지_쪽_요금을_뺀_값만_보인다() {
        stubOthersPlanWithHome();
        Plan src = planMapper.selectById(7);
        src.setMoveFare(12000);
        src.setMoveFarePublic(4500);
        src.setParkingCost(6000);
        src.setTotalCost(999999);

        PlanDetail detail = service.get(7, member("ssafy"));

        Plan p = detail.getPlan();
        assertEquals(4500, p.getMoveFare()); // 출발지·귀가지 구간을 뺀 시내 교통비
        assertNull(p.getMoveFarePublic());
        assertEquals(6000, p.getParkingCost());
        // 장소 비용 0 + 두 번째 블록으로 가는 고속버스 59,800 + 4,500 + 6,000 (첫 블록 열차·귀가 항공 제외)
        assertEquals(59800 + 4500 + 6000, p.getTotalCost());
    }

    @Test
    void 내_계획_경비_값은_그대로_저장하고_음수나_너무_큰_값은_거절한다() {
        PlanRequest r = request(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1));
        r.setMoveFare(5000);
        r.setMoveFarePublic(8000); // 전체보다 클 수 없다
        r.setParkingCost(3000);
        stubInsert(1);

        service.create(member("ssafy"), r);

        ArgumentCaptor<Plan> plan = ArgumentCaptor.forClass(Plan.class);
        verify(planMapper).insert(plan.capture());
        assertEquals(5000, plan.getValue().getMoveFare());
        assertEquals(5000, plan.getValue().getMoveFarePublic());
        assertEquals(3000, plan.getValue().getParkingCost());

        PlanRequest bad = request(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1));
        bad.setParkingCost(-1);
        assertBadRequest(bad, "경비 값을 확인해 주세요.");
        bad.setParkingCost(PlanServiceImpl.MAX_COST + 1);
        assertBadRequest(bad, "경비 값을 확인해 주세요.");
    }

    @Test
    void 남의_공개_계획을_보면_출발지_귀가지와_그_길은_숨긴다() {
        stubOthersPlanWithHome();

        PlanDetail detail = service.get(7, member("ssafy"));

        assertNull(detail.getPlan().getOrigin());
        assertNull(detail.getReturnTransit());
        assertEquals(List.of(1), detail.getTransits().stream().map(PlanTransit::getToRegionIdx).toList()); // 첫 블록으로 오는 편은 뺀다
        assertNull(detail.getItems().get(0).getLegChoice()); // 출발지 → 첫 장소 경로
        assertNull(detail.getPlan().getReturnLegChoice()); // 마지막 장소 → 귀가지 경로
        assertNull(detail.getPlan().getReturnLegMode());
        var json = tools.jackson.databind.json.JsonMapper.builder().build().valueToTree(detail.getPlan());
        for (String field : List.of("origin", "returnTo", "returnMode", "returnLegMode", "returnLegChoice")) {
            assertFalse(json.has(field), field);
        }
    }

    @Test
    void 내_계획은_출발지_귀가지까지_보인다() {
        stubOthersPlanWithHome();

        PlanDetail detail = service.get(7, member("traveler1"));

        assertEquals("우리 집", detail.getPlan().getOrigin().getName());
        assertEquals("AIR", detail.getReturnTransit().getMode());
        assertEquals(2, detail.getTransits().size());
        assertNotNull(detail.getItems().get(0).getLegChoice());
        assertEquals("WALK", detail.getPlan().getReturnLegMode());
        assertNotNull(detail.getPlan().getReturnLegChoice());
    }

    @Test
    void 남의_계획을_복사하면_출발지_귀가지와_그_길은_가져오지_않는다() {
        stubOthersPlanWithHome();
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(area(903, 1, 3), area(901, 6, 1)));
        stubInsert(99);

        service.copy(member("ssafy"), 7, null);

        ArgumentCaptor<Plan> plan = ArgumentCaptor.forClass(Plan.class);
        verify(planMapper).insert(plan.capture());
        assertNull(plan.getValue().getOrigin());
        assertNull(plan.getValue().getReturnTo());
        assertNull(plan.getValue().getReturnLegChoice());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PlanTransit>> rows = ArgumentCaptor.forClass(List.class);
        verify(planTransitMapper).insertBatch(anyInt(), rows.capture());
        assertEquals(1, rows.getValue().size()); // 두 번째 블록으로 가는 편만
        assertEquals("EXPRESS", rows.getValue().get(0).getMode());
        assertNull(savedItems().get(0).getLegChoice());
    }

    @Test
    void 방장이_자신의_개인_계획을_가져와도_양끝_구간을_복사하지_않는다() {
        stubOthersPlanWithHome();
        when(planItemMapper.selectAreas(anyCollection())).thenReturn(List.of(area(903, 1, 3), area(901, 6, 1)));
        stubInsert(99);

        assertEquals(99, service.copyFor(member("traveler1"), 7, null));

        ArgumentCaptor<Plan> plan = ArgumentCaptor.forClass(Plan.class);
        verify(planMapper).insert(plan.capture());
        assertNull(plan.getValue().getOrigin());
        assertNull(plan.getValue().getReturnTo());
        assertNull(plan.getValue().getReturnLegMode());
        assertNull(plan.getValue().getReturnLegChoice());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PlanTransit>> rows = ArgumentCaptor.forClass(List.class);
        verify(planTransitMapper).insertBatch(anyInt(), rows.capture());
        assertEquals(List.of("EXPRESS"), rows.getValue().stream().map(PlanTransit::getMode).toList());
        assertNull(savedItems().get(0).getLegChoice());
    }

    @Test
    void 기존_여행방_계획안을_방장이_읽어도_양끝_구간을_숨긴다() {
        stubOthersPlanWithHome();

        PlanDetail detail = service.getRoomPlan(7, member("traveler1"));

        assertNull(detail.getPlan().getOrigin());
        assertNull(detail.getPlan().getReturnTo());
        assertNull(detail.getPlan().getReturnLegChoice());
        assertNull(detail.getReturnTransit());
        assertNull(detail.getItems().get(0).getLegChoice());
        assertEquals(List.of(1), detail.getTransits().stream().map(PlanTransit::getToRegionIdx).toList());
    }


    @Test
    void 타인의_공개_계획을_복사하면_일반_장소_좌표만_유지한다() {
        when(planMapper.selectById(7)).thenReturn(plan(7, "traveler1", true));
        PlanRegion region = region(1, 35, 2);
        region.setRegionId(70);
        when(planRegionMapper.selectByPlan(7)).thenReturn(List.of(region));
        PlanItem hotel = custom(1, "별빛 호텔", 35, 2, "HOTEL");
        PlanItem place = custom(1, "산책로", 35, 2, "PLACE");
        for (PlanItem item : List.of(hotel, place)) {
            item.setRegionId(70);
            item.setAreaCode(35);
            item.setSiGunGuCode(2);
            item.setLegChoice("숙소 좌표가 포함된 경로");
        }
        place.getPlace().setLat(35.831234);
        when(planItemMapper.selectByPlan(7)).thenReturn(List.of(hotel, place));
        when(planItemMapper.selectRegionName(35, 2)).thenReturn(regionName(35, 2, "경주시"));
        stubInsert(99);

        service.copy(member("ssafy"), 7, null);

        List<PlanItem> copy = savedItems();
        assertEquals("숙소", copy.get(0).getTitle());
        assertNull(copy.get(0).getLatitude());
        assertNull(copy.get(0).getPlace().getAddr());
        assertNull(copy.get(0).getPlace().getKakaoId());
        assertNull(copy.get(1).getLegChoice());
        assertEquals("산책로", copy.get(1).getTitle());
        assertEquals(35.831234, copy.get(1).getLatitude());
        assertNull(copy.get(1).getPlace().getAddr());
    }

}
