package com.ssafy.bu0305.model.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.model.dto.Plan;
import com.ssafy.bu0305.model.dto.PlanItem;

/** 로컬 DB 필요 (테스트 후 롤백) : 배치 저장 후 Day·순서대로 조회되는지 */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@Transactional
class PlanMapperTest {

    @Autowired
    PlanMapper planMapper;
    @Autowired
    PlanItemMapper planItemMapper;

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
        assertEquals(3, planItemMapper.countExisting(List.of(a, b, c)));
        assertEquals(3, planMapper.selectById(plan.getPlanId()).getItemCount());
    }

    private PlanItem item(int day, int seq, int no) {
        PlanItem it = new PlanItem();
        it.setDayNo(day);
        it.setSeq(seq);
        it.setAttractionNo(no);
        return it;
    }
}
