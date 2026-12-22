package com.ssafy.bu0305.model.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.Plan;
import com.ssafy.bu0305.model.dto.PlanChecklistItem;
import com.ssafy.bu0305.model.mapper.PlanChecklistMapper;
import com.ssafy.bu0305.model.mapper.PlanMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PlanChecklistServiceImpl implements PlanChecklistService {

    static final int MAX_ITEMS = 100;
    static final int MAX_TITLE = 60;
    static final int MAX_CATEGORY = 20;

    private final PlanMapper planMapper;
    private final PlanChecklistMapper checklistMapper;

    @Override
    public List<PlanChecklistItem> list(Member login, int planId) {
        requireOwnedPersonalPlan(login, planId, false);
        return checklistMapper.selectByPlan(planId);
    }

    @Override
    @Transactional
    public PlanChecklistItem add(Member login, int planId, String title, String category) {
        requireOwnedPersonalPlan(login, planId, true);
        String cleanTitle = cleanTitle(title);
        String cleanCategory = cleanCategory(category);
        if (checklistMapper.countByPlan(planId) >= MAX_ITEMS) {
            throw ApiException.conflict("준비물은 계획마다 100개까지 담을 수 있어요.");
        }
        PlanChecklistItem item = new PlanChecklistItem();
        item.setPlanId(planId);
        item.setTitle(cleanTitle);
        item.setCategory(cleanCategory);
        item.setChecked(false);
        item.setSeq(checklistMapper.maxSeq(planId) + 1);
        checklistMapper.insert(item);
        PlanChecklistItem saved = checklistMapper.selectById(item.getItemId());
        return saved != null ? saved : item;
    }

    @Override
    @Transactional
    public BatchResult addBatch(Member login, int planId, List<ItemInput> items) {
        requireOwnedPersonalPlan(login, planId, true);
        if (items == null || items.isEmpty()) {
            throw ApiException.badRequest("추가할 준비물을 골라 주세요.");
        }
        List<PlanChecklistItem> existing = checklistMapper.selectByPlan(planId);
        Set<String> seen = new HashSet<>();
        for (PlanChecklistItem it : existing) {
            if (it.getTitle() != null) {
                seen.add(normalizeKey(it.getTitle()));
            }
        }

        List<ItemInput> toInsert = new ArrayList<>();
        int skipped = 0;
        for (ItemInput raw : items) {
            if (raw == null || raw.title() == null || raw.title().isBlank()) {
                skipped++;
                continue;
            }
            String cleanTitle = cleanTitle(raw.title());
            String key = normalizeKey(cleanTitle);
            if (!seen.add(key)) {
                skipped++;
                continue;
            }
            toInsert.add(new ItemInput(cleanTitle, cleanCategory(raw.category())));
        }

        if (existing.size() + toInsert.size() > MAX_ITEMS) {
            throw ApiException.conflict("준비물은 계획마다 100개까지 담을 수 있어요.");
        }

        int seq = checklistMapper.maxSeq(planId);
        List<PlanChecklistItem> added = new ArrayList<>();
        for (ItemInput input : toInsert) {
            PlanChecklistItem item = new PlanChecklistItem();
            item.setPlanId(planId);
            item.setTitle(input.title());
            item.setCategory(input.category());
            item.setChecked(false);
            item.setSeq(++seq);
            checklistMapper.insert(item);
            PlanChecklistItem saved = checklistMapper.selectById(item.getItemId());
            added.add(saved != null ? saved : item);
        }
        return new BatchResult(added, skipped);
    }

    @Override
    @Transactional
    public PlanChecklistItem update(Member login, int planId, int itemId, String title, Boolean checked) {
        requireOwnedPersonalPlan(login, planId, false);
        PlanChecklistItem existing = requireItemInPlan(planId, itemId);
        String cleanTitle = title == null ? null : cleanTitle(title);
        if (cleanTitle == null && checked == null) {
            return existing;
        }
        checklistMapper.update(itemId, cleanTitle, checked);
        PlanChecklistItem saved = checklistMapper.selectById(itemId);
        if (saved != null) {
            return saved;
        }
        if (cleanTitle != null) {
            existing.setTitle(cleanTitle);
        }
        if (checked != null) {
            existing.setChecked(checked);
        }
        return existing;
    }

    @Override
    @Transactional
    public void remove(Member login, int planId, int itemId) {
        requireOwnedPersonalPlan(login, planId, false);
        requireItemInPlan(planId, itemId);
        checklistMapper.delete(itemId);
    }

    private Plan requireOwnedPersonalPlan(Member login, int planId, boolean lock) {
        Plan plan = lock ? planMapper.lockPlan(planId) : planMapper.selectById(planId);
        if (plan == null || (!lock && planMapper.isRoomProposal(planId))
                || (!Boolean.TRUE.equals(plan.getIsPublic()) && !plan.getUserId().equals(login.getUserId()))) {
            throw ApiException.notFound("여행 계획을 찾을 수 없어요.");
        }
        if (!plan.getUserId().equals(login.getUserId())) {
            throw ApiException.forbidden("내 여행 계획의 준비물만 관리할 수 있어요.");
        }
        return plan;
    }

    private PlanChecklistItem requireItemInPlan(int planId, int itemId) {
        PlanChecklistItem item = checklistMapper.selectById(itemId);
        if (item == null || item.getPlanId() == null || item.getPlanId() != planId) {
            throw ApiException.notFound("준비물 항목을 찾을 수 없어요.");
        }
        return item;
    }

    private String cleanTitle(String title) {
        String clean = title == null ? "" : title.trim();
        if (clean.isEmpty() || clean.length() > MAX_TITLE) {
            throw ApiException.badRequest("준비물 이름은 1~60자로 써 주세요.");
        }
        return clean;
    }

    private String cleanCategory(String category) {
        if (category == null || category.isBlank()) {
            return null;
        }
        String clean = category.trim();
        return clean.length() > MAX_CATEGORY ? clean.substring(0, MAX_CATEGORY) : clean;
    }

    private static String normalizeKey(String s) {
        return s.trim().toLowerCase(Locale.ROOT);
    }
}
