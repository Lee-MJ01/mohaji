package com.ssafy.bu0305.controller.api;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.auth.Viewer;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.Plan;
import com.ssafy.bu0305.model.dto.PlanDetail;
import com.ssafy.bu0305.model.dto.PlanRequest;
import com.ssafy.bu0305.model.dto.PlanShowcase;
import com.ssafy.bu0305.model.dto.ViewTarget;
import com.ssafy.bu0305.model.service.PlanService;
import com.ssafy.bu0305.model.service.ViewCountService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** 여행 계획 (F104) : 목록·저장은 로그인, 상세는 공개 계획이면 누구나 (권한은 서비스에서 판단) */
@RestController
@RequestMapping("/api/plans")
@RequiredArgsConstructor
public class PlanRestController {

    private final PlanService planService;
    private final ViewCountService viewCountService;

    @GetMapping("/me")
    public List<Plan> mine(@LoginMember Member login) {
        return planService.mine(login);
    }

    @GetMapping("/public")
    public PageResponse<Plan> publicPlans(@RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "12") int size, @RequestParam(defaultValue = "latest") String sort) {
        return planService.publicPlans(page, size, sort);
    }

    @GetMapping("/showcase")
    public PlanShowcase showcase() {
        return planService.showcase();
    }

    @PutMapping("/{id:\\d+}/like")
    public PlanService.LikeResult like(@LoginMember Member login, @PathVariable int id) {
        return planService.like(login, id);
    }

    @DeleteMapping("/{id:\\d+}/like")
    public PlanService.LikeResult unlike(@LoginMember Member login, @PathVariable int id) {
        return planService.unlike(login, id);
    }

    @GetMapping("/{id:\\d+}")
    public PlanDetail detail(@LoginMember(required = false) Member login, @PathVariable int id, Viewer viewer) {
        PlanDetail detail = planService.get(id, login); // 비공개 계획을 남이 열면 여기서 404 → 세지 않음
        if (viewCountService.countView(ViewTarget.PLAN, id, viewer)) {
            detail.getPlan().setHit(detail.getPlan().getHit() + 1);
        }
        return detail;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Integer> create(@LoginMember Member login, @Valid @RequestBody PlanRequest req) {
        return Map.of("planId", planService.create(login, req));
    }

    @PutMapping("/{id:\\d+}")
    public Map<String, Integer> update(@LoginMember Member login, @PathVariable int id,
            @Valid @RequestBody PlanRequest req) {
        planService.update(login, id, req);
        return Map.of("planId", id);
    }

    @DeleteMapping("/{id:\\d+}")
    public Map<String, String> remove(@LoginMember Member login, @PathVariable int id) {
        planService.remove(login, id);
        return Map.of("message", "삭제했어요.");
    }

    /** 계획 복사 (가져가기) : 공개 계획이나 내 계획을 내 계획으로. 본문 { title } 선택 → 201 { planId } */
    @PostMapping("/{id:\\d+}/copy")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Integer> copy(@LoginMember Member login, @PathVariable int id,
            @RequestBody(required = false) Map<String, String> body) {
        return Map.of("planId", planService.copy(login, id, body == null ? null : body.get("title")));
    }

    /** 관광지 상세·목록에서 "계획에 담기" */
    @PostMapping("/{id:\\d+}/items")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> addItem(@LoginMember Member login, @PathVariable int id,
            @RequestBody Map<String, Integer> body) {
        Integer attractionNo = body.get("attractionNo");
        if (attractionNo == null) {
            throw ApiException.badRequest("관광지를 골라 주세요.");
        }
        planService.addItem(login, id, attractionNo);
        return Map.of("message", "담았어요.");
    }
}
