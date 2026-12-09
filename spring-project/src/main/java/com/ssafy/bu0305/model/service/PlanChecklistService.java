package com.ssafy.bu0305.model.service;

import java.util.List;

import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PlanChecklistItem;

/** 개인 여행 계획 준비물 체크리스트 서비스 */
public interface PlanChecklistService {

    record ItemInput(String title, String category) {
    }

    record BatchResult(List<PlanChecklistItem> added, int skippedCount) {
    }

    List<PlanChecklistItem> list(Member login, int planId);

    PlanChecklistItem add(Member login, int planId, String title, String category);

    BatchResult addBatch(Member login, int planId, List<ItemInput> items);

    PlanChecklistItem update(Member login, int planId, int itemId, String title, Boolean checked);

    void remove(Member login, int planId, int itemId);
}
