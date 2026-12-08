package com.ssafy.bu0305.model.service;

import com.ssafy.bu0305.model.dto.RouteDtos.LegsRequest;
import com.ssafy.bu0305.model.dto.RouteDtos.LegsResponse;
import com.ssafy.bu0305.model.dto.RouteDtos.OptimizeRequest;
import com.ssafy.bu0305.model.dto.RouteDtos.OptimizeResult;
import com.ssafy.bu0305.model.dto.RouteDtos.OptionsRequest;
import com.ssafy.bu0305.model.dto.RouteDtos.OptionsResponse;

/** 길 최적화 : 구간 이동 시간·경로선, 블록 안 방문 순서 최적화 */
public interface RouteService {

    int MAX_LEGS = 40;

    LegsResponse legs(LegsRequest req);

    /** 한 구간의 경로 후보들 (이동 방법 고르기). 키가 없거나 실패하면 추정 후보 하나 */
    OptionsResponse options(OptionsRequest req);

    OptimizeResult optimize(OptimizeRequest req);
}
