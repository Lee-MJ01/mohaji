package com.ssafy.bu0305.model.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.model.dto.Plan;
import com.ssafy.bu0305.model.dto.PlanItem;
import com.ssafy.bu0305.model.dto.PlanRegion;

/** 로컬 DB 필요 (테스트 후 롤백) : 배치 저장 후 Day·순서대로 조회되는지 */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@Transactional
class PlanMapperTest {

    @Autowired
    PlanMapper planMapper;
    @Autowired
    PlanItemMapper planItemMapper;
    @Autowired
    PlanRegionMapper regionMapper;
    @Autowired
    PlanTransitMapper transitMapper;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void 같은_회원의_좋아요는_한_줄이고_계획을_지우면_함께_사라진다() {
        jdbc.update("INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain) VALUES (?, ?, 'x', ?, 'example.test')",
                "plan_like_fixture", "좋아요 테스트", "plan_like_fixture");
        Plan plan = new Plan();
        plan.setUserId("ssafy");
        plan.setTitle("좋아요 매퍼 테스트");
        plan.setStartDate(LocalDate.of(2026, 12, 20));
        plan.setEndDate(plan.getStartDate());
        plan.setIsPublic(true);
        planMapper.insert(plan);
        int planId = plan.getPlanId();

        assertEquals(0, planMapper.selectLikeCount(planId));
        assertEquals(1, planMapper.insertLike(planId, "plan_like_fixture"));
        assertEquals(0, planMapper.insertLike(planId, "plan_like_fixture"));
        planMapper.updateLikeCount(planId);
        assertEquals(1, planMapper.selectLikeCount(planId));
        assertEquals(true, planMapper.existsLike(planId, "plan_like_fixture"));
        assertEquals(1, planMapper.deleteLike(planId, "plan_like_fixture"));
        planMapper.updateLikeCount(planId);
        assertEquals(0, planMapper.selectLikeCount(planId));
        planMapper.insertLike(planId, "plan_like_fixture");
        planMapper.delete(planId);
        assertEquals(false, planMapper.existsLike(planId, "plan_like_fixture"));
    }

    @Test
    void insertBatch_후_selectByPlan은_Day와_순서대로_돌려준다() {
        Plan plan = new Plan();
        plan.setUserId("ssafy");
        plan.setTitle("매퍼 테스트");
        plan.setStartDate(LocalDate.of(2026, 12, 20));
        plan.setEndDate(LocalDate.of(2026, 12, 21));
        plan.setIsPublic(false);
        planMapper.insert(plan);

        // 샘플 계획 1번(서울 3일 여행)의 장소에서 서로 다른 관광지 번호 3개를 가져온다
        List<PlanItem> sample = planItemMapper.selectByPlan(1);
        int a = sample.get(0).getAttractionNo();
        int b = sample.get(1).getAttractionNo();
        int c = sample.get(2).getAttractionNo();
        List<PlanItem> items = new ArrayList<>(List.of(item(2, 1, a), item(1, 2, b), item(1, 1, c)));
        planItemMapper.insertBatch(plan.getPlanId(), items);

        List<PlanItem> saved = planItemMapper.selectByPlan(plan.getPlanId());
        assertEquals(List.of(c, b, a), saved.stream().map(PlanItem::getAttractionNo).toList());
        assertEquals(1, planItemMapper.maxSeq(plan.getPlanId(), 2));
        assertEquals(0, planItemMapper.maxSeq(plan.getPlanId(), 5));
        assertEquals(3, planItemMapper.selectAreas(List.of(a, b, c)).size());
        assertEquals(3, planMapper.selectById(plan.getPlanId()).getItemCount());
    }

    @Test
    void 지역_블록을_저장하면_장소가_regionId로_이어지고_이름이_조인된다() {
        Plan plan = new Plan();
        plan.setUserId("ssafy");
        plan.setTitle("블록 테스트");
        plan.setStartDate(LocalDate.of(2026, 12, 20));
        plan.setEndDate(LocalDate.of(2026, 12, 20));
        plan.setIsPublic(false);
        planMapper.insert(plan); // defaultMode·autoWalk 가 null 이어도 기본값으로 들어간다
        assertEquals("TRANSIT", planMapper.selectById(plan.getPlanId()).getDefaultMode());

        int no = planItemMapper.selectByPlan(1).get(0).getAttractionNo();
        var area = planItemMapper.selectAreas(List.of(no)).get(0);
        var key = com.ssafy.bu0305.model.dto.RegionKey.of(area.getAreaCode(), area.getSiGunGuCode());
        PlanRegion r = new PlanRegion();
        r.setPlanId(plan.getPlanId());
        r.setDayNo(1);
        r.setSeq(1);
        r.setSidoCode(key.sidoCode());
        r.setGugunCode(key.gugunCode());
        r.setMode("WALK");
        r.setUid("8f0c0000-0000-4000-8000-000000000001");
        regionMapper.insert(r);

        PlanItem it = item(1, 1, no);
        it.setRegionId(r.getRegionId());
        it.setUid("1a2b0000-0000-4000-8000-000000000001");
        it.setPinned(true);
        it.setLegMode("CAR");
        it.setStayMinutes(45);
        it.setLegChoice("{\"mode\":\"TRANSIT\",\"label\":\"지하철\",\"minutes\":33}");
        planItemMapper.insertBatch(plan.getPlanId(), List.of(it));

        List<PlanRegion> regions = regionMapper.selectByPlan(plan.getPlanId());
        assertEquals(1, regions.size());
        assertEquals("WALK", regions.get(0).getMode());
        assertEquals("8f0c0000-0000-4000-8000-000000000001", regions.get(0).getUid()); // 14_plan_uid.sql
        assertEquals(com.ssafy.bu0305.model.dto.RegionKey.name(area.getAreaCode(), area.getSidoName(), area.getGugunName()),
                regions.get(0).getName());
        PlanItem saved = planItemMapper.selectByPlan(plan.getPlanId()).get(0);
        assertEquals(r.getRegionId(), saved.getRegionId());
        assertEquals("1a2b0000-0000-4000-8000-000000000001", saved.getUid());
        assertEquals(true, saved.isPinned());
        assertEquals("CAR", saved.getLegMode());
        assertEquals(45, saved.getStayMinutes());
        assertEquals("{\"mode\":\"TRANSIT\",\"label\":\"지하철\",\"minutes\":33}", saved.getLegChoice());
        assertEquals(area.getAreaCode(), saved.getAreaCode());

        // 교통편 : 도착 블록에 붙고, 요금은 목록 요약 총 경비에 더해진다
        com.ssafy.bu0305.model.dto.PlanTransit t = new com.ssafy.bu0305.model.dto.PlanTransit();
        t.setToRegionId(r.getRegionId());
        t.setMode("TRAIN");
        t.setFromName("서울");
        t.setToName("부산");
        t.setDepTime(java.time.LocalDateTime.of(2026, 12, 20, 9, 0));
        t.setFare(59800);
        t.setFromLat(37.554);
        t.setFromLng(126.970);
        t.setInChoice("{\"mode\":\"CAR\"}");
        transitMapper.insertBatch(plan.getPlanId(), List.of(t));
        var savedT = transitMapper.selectByPlan(plan.getPlanId());
        assertEquals("TRAIN", savedT.get(0).getMode());
        assertEquals(java.time.LocalDateTime.of(2026, 12, 20, 9, 0), savedT.get(0).getDepTime());
        assertEquals(59800, planMapper.selectById(plan.getPlanId()).getTotalCost());
        assertEquals(37.554, savedT.get(0).getFromLat());
        assertEquals("{\"mode\":\"CAR\"}", savedT.get(0).getInChoice());
        assertEquals(java.time.LocalTime.of(9, 0), planMapper.selectById(plan.getPlanId()).getDayStart()); // 기본 09:00

        regionMapper.deleteByPlan(plan.getPlanId()); // 블록을 지우면 장소·교통편도 함께 (ON DELETE CASCADE)
        assertEquals(0, planItemMapper.selectByPlan(plan.getPlanId()).size());
        assertEquals(0, transitMapper.selectByPlan(plan.getPlanId()).size());
    }

    private PlanItem item(int day, int seq, int no) {
        PlanItem it = new PlanItem();
        it.setUid(java.util.UUID.randomUUID().toString()); // 14_plan_uid.sql 이후 NOT NULL (서비스를 거치면 서버가 채운다)
        it.setDayNo(day);
        it.setSeq(seq);
        it.setAttractionNo(no);
        return it;
    }
}
