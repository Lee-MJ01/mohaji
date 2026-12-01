package com.ssafy.bu0305.controller.api;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.RouteDtos.LegsRequest;
import com.ssafy.bu0305.model.dto.RouteDtos.LegsResponse;
import com.ssafy.bu0305.model.dto.RouteDtos.OptimizeRequest;
import com.ssafy.bu0305.model.dto.RouteDtos.OptimizeResult;
import com.ssafy.bu0305.model.dto.RouteDtos.OptionsRequest;
import com.ssafy.bu0305.model.dto.RouteDtos.OptionsResponse;
import com.ssafy.bu0305.model.service.RouteService;

import lombok.RequiredArgsConstructor;

/** 길 최적화 (계획 에디터용). 카카오 호출 쿼터를 지키려고 로그인한 사람만 쓴다 */
@RestController
@RequestMapping("/api/routes")
@RequiredArgsConstructor
public class RouteRestController {

    private final RouteService routeService;

    /** 구간별 이동 시간·거리·요금·경로선 (키가 없거나 실패하면 추정값, estimated=true) */
    @PostMapping("/legs")
    public LegsResponse legs(@LoginMember Member login, @RequestBody LegsRequest req) {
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
