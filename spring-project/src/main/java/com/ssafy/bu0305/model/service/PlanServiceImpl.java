package com.ssafy.bu0305.model.service;

import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.Plan;
import com.ssafy.bu0305.model.dto.PlanDetail;
import com.ssafy.bu0305.model.dto.PlanItem;
import com.ssafy.bu0305.model.dto.PlanRequest;
import com.ssafy.bu0305.model.mapper.PlanItemMapper;
import com.ssafy.bu0305.model.mapper.PlanMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PlanServiceImpl implements PlanService {

    static final int MAX_DAYS = 30;
    static final int MAX_ITEMS = 100;
    private static final int MAX_SIZE = 50;

    private final PlanMapper planMapper;
    private final PlanItemMapper planItemMapper;

    @Override
    public List<Plan> mine(Member login) {
        return planMapper.selectMine(login.getUserId());
    }

    @Override
    public PageResponse<Plan> publicPlans(int page, int size, String sort) {
        int p = Math.max(page, 1);
        int s = Math.min(Math.max(size, 1), MAX_SIZE);
        int total = planMapper.countPublic();
        List<Plan> items = total == 0 ? List.of() : planMapper.selectPublic((p - 1) * s, s, "views".equals(sort) ? "views" : "latest");
        return new PageResponse<>(items, total, p, s);
    }

    @Override
    public PlanDetail get(int planId, Member login) {
        Plan plan = findPlan(planId);
        boolean owner = login != null && plan.getUserId().equals(login.getUserId());
        boolean visible = Boolean.TRUE.equals(plan.getIsPublic()) || owner || (login != null && login.isAdmin());
        if (!visible) {
            throw ApiException.forbidden("비공개 계획이에요.");
        }
        return new PlanDetail(plan, planItemMapper.selectByPlan(planId), owner);
    }

    @Override
    @Transactional
    public int create(Member login, PlanRequest req) {
        validate(req);
        Plan plan = toPlan(req);
        plan.setUserId(login.getUserId());
        planMapper.insert(plan);
        saveItems(plan.getPlanId(), req.getItems());
        return plan.getPlanId();
    }

    @Override
    @Transactional
    public void update(Member login, int planId, PlanRequest req) {
        Plan current = findOwned(planId, login);
        validate(req);
        Plan plan = toPlan(req);
        plan.setPlanId(current.getPlanId());
        planMapper.update(plan);
        planItemMapper.deleteByPlan(planId); // 항목 전체 교체
        saveItems(planId, req.getItems());
    }

    @Override
    @Transactional
    public void remove(Member login, int planId) {
        findOwned(planId, login);
        planMapper.delete(planId); // 항목은 ON DELETE CASCADE
    }

    @Override
    @Transactional
    public void addItem(Member login, int planId, int attractionNo) {
        Plan plan = findOwned(planId, login);
        if (planItemMapper.countExisting(Set.of(attractionNo)) != 1) {
            throw ApiException.badRequest("없는 관광지예요.");
        }
        int lastDay = (int) ChronoUnit.DAYS.between(plan.getStartDate(), plan.getEndDate()) + 1;
        if (planItemMapper.existsInDay(planId, lastDay, attractionNo) > 0) {
            throw ApiException.conflict("이미 담긴 장소예요.");
        }
        PlanItem item = new PlanItem();
        item.setDayNo(lastDay);
        item.setSeq(planItemMapper.maxSeq(planId, lastDay) + 1);
        item.setAttractionNo(attractionNo);
        planItemMapper.insertBatch(planId, List.of(item));
    }

    // ------------------------------------------------------------------

    private Plan findPlan(int planId) {
        Plan plan = planMapper.selectById(planId);
        if (plan == null) {
            throw ApiException.notFound("여행 계획을 찾을 수 없어요.");
        }
        return plan;
    }

    private Plan findOwned(int planId, Member login) {
        Plan plan = findPlan(planId);
        if (!plan.getUserId().equals(login.getUserId())) {
            throw ApiException.forbidden("내 계획만 고칠 수 있어요.");
        }
        return plan;
    }

    private Plan toPlan(PlanRequest req) {
        Plan plan = new Plan();
        plan.setTitle(req.getTitle());
        plan.setStartDate(req.getStartDate());
        plan.setEndDate(req.getEndDate());
        plan.setBudget(req.getBudget());
        plan.setMemo(req.getMemo());
        plan.setIsPublic(Boolean.TRUE.equals(req.getIsPublic()));
        return plan;
    }

    /** 검증 + 정리 : 제목 trim, 날짜·기간, 장소 Day 범위, seq 는 서버가 Day 별로 다시 매긴다 */
    void validate(PlanRequest req) {
        String title = req.getTitle() == null ? "" : req.getTitle().trim();
        if (title.isEmpty() || title.length() > 100) {
            throw ApiException.badRequest("제목은 1~100자로 입력해 주세요.");
        }
        req.setTitle(title);
        if (req.getStartDate() == null || req.getEndDate() == null) {
            throw ApiException.badRequest("출발일과 도착일을 골라 주세요.");
        }
        if (req.getEndDate().isBefore(req.getStartDate())) {
            throw ApiException.badRequest("도착일이 출발일보다 빨라요.");
        }
        long days = ChronoUnit.DAYS.between(req.getStartDate(), req.getEndDate()) + 1;
        if (days > MAX_DAYS) {
            throw ApiException.badRequest("여행 기간은 30일까지예요.");
        }
        if (req.getBudget() != null && req.getBudget() < 0) {
            throw ApiException.badRequest("예산은 0 이상이어야 해요.");
        }

        List<PlanItem> items = req.getItems() == null ? List.of() : req.getItems();
        if (items.size() > MAX_ITEMS) {
            throw ApiException.badRequest("장소는 100개까지 담을 수 있어요.");
        }
        Map<Integer, Integer> seqByDay = new HashMap<>();
        for (PlanItem it : items) {
            if (it.getDayNo() < 1 || it.getDayNo() > days) {
                throw ApiException.badRequest("일정 일차가 여행 기간을 벗어났어요.");
            }
            if (it.getCost() != null && it.getCost() < 0) {
                throw ApiException.badRequest("비용은 0 이상이어야 해요.");
            }
            it.setSeq(seqByDay.merge(it.getDayNo(), 1, Integer::sum)); // 받은 순서 유지, 1부터 재배정
        }
        Set<Integer> nos = items.stream().map(PlanItem::getAttractionNo).collect(Collectors.toSet());
        if (!nos.isEmpty() && planItemMapper.countExisting(nos) != nos.size()) {
            throw ApiException.badRequest("없는 관광지가 있어요.");
        }
    }

    private void saveItems(int planId, List<PlanItem> items) {
        if (items != null && !items.isEmpty()) {
            planItemMapper.insertBatch(planId, items);
        }
    }
}
