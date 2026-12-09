package com.ssafy.bu0305.controller.api;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PlanChecklistItem;
import com.ssafy.bu0305.model.service.PlanChecklistService;
import com.ssafy.bu0305.model.service.PlanChecklistService.BatchResult;
import com.ssafy.bu0305.model.service.PlanChecklistService.ItemInput;

import lombok.RequiredArgsConstructor;

/** 개인 여행 계획 준비물 체크리스트 (소유자 전용) */
@RestController
@RequestMapping("/api/plans/{planId:\\d+}/checklist")
@RequiredArgsConstructor
public class PlanChecklistRestController {

    public record ChecklistRequest(String title, String category, Boolean checked) {
    }

    public record ChecklistBatchRequest(List<ItemInput> items) {
    }

    private final PlanChecklistService checklistService;

    @GetMapping
    public List<PlanChecklistItem> list(@LoginMember Member login, @PathVariable int planId) {
        return checklistService.list(login, planId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PlanChecklistItem add(@LoginMember Member login, @PathVariable int planId,
            @RequestBody ChecklistRequest req) {
        return checklistService.add(login, planId, req == null ? null : req.title(),
                req == null ? null : req.category());
    }

    @PostMapping("/batch")
    @ResponseStatus(HttpStatus.CREATED)
    public BatchResult addBatch(@LoginMember Member login, @PathVariable int planId,
            @RequestBody ChecklistBatchRequest req) {
        return checklistService.addBatch(login, planId, req == null ? null : req.items());
    }

    @PatchMapping("/{itemId:\\d+}")
    public PlanChecklistItem update(@LoginMember Member login, @PathVariable int planId, @PathVariable int itemId,
            @RequestBody ChecklistRequest req) {
        return checklistService.update(login, planId, itemId, req == null ? null : req.title(),
                req == null ? null : req.checked());
    }

    @DeleteMapping("/{itemId:\\d+}")
    public Map<String, String> remove(@LoginMember Member login, @PathVariable int planId, @PathVariable int itemId) {
        checklistService.remove(login, planId, itemId);
        return Map.of("message", "준비물을 지웠어요.");
    }
}
