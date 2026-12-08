package com.ssafy.bu0305.controller.api;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.RouteDtos.LegsRequest;
import com.ssafy.bu0305.model.dto.RouteDtos.LegsResponse;
import com.ssafy.bu0305.model.dto.RouteDtos.OptimizeRequest;
import com.ssafy.bu0305.model.dto.RouteDtos.OptimizeResult;
import com.ssafy.bu0305.model.dto.RouteDtos.OptionsRequest;
import com.ssafy.bu0305.model.dto.RouteDtos.OptionsResponse;
import com.ssafy.bu0305.model.service.GuestRouteLimiter;
import com.ssafy.bu0305.model.service.RouteService;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;

/** legs는 계획 보기 화면을 위해 비로그인도 허용(세션·IP 제한), options·optimize는 로그인 전용. */
@RestController
@RequestMapping("/api/routes")
@RequiredArgsConstructor
public class RouteRestController {

    private final RouteService routeService;
    private final GuestRouteLimiter guestLimiter;

    /** 구간별 이동 시간·거리·요금·경로선 (키가 없거나 실패하면 추정값, estimated=true) */
    @PostMapping("/legs")
    public LegsResponse legs(@LoginMember(required = false) Member login, HttpServletRequest request,
            @RequestBody LegsRequest req) {
        int legCount = req.legs() == null ? 0 : req.legs().size();
        if (legCount > RouteService.MAX_LEGS) {
            throw ApiException.badRequest("구간은 한 번에 40개까지 계산할 수 있어요.");
        }
        if (login == null) {
            guestLimiter.check(request.getSession().getId(), request.getRemoteAddr(), legCount);
        }
        return routeService.legs(req);
    }

    /** 한 구간의 경로 후보들 (구간 칩을 눌러 이동 방법 고르기) */
    @PostMapping("/options")
    public OptionsResponse options(@LoginMember Member login, @RequestBody OptionsRequest req) {
        return routeService.options(req);
    }

    /** 블록 안 방문 순서 최적화 (추정 이동 시간 기준) */
    @PostMapping("/optimize")
    public OptimizeResult optimize(@LoginMember Member login, @RequestBody OptimizeRequest req) {
        return routeService.optimize(req);
    }
}
