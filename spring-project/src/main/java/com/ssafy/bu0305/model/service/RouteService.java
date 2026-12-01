package com.ssafy.bu0305.model.service;

import com.ssafy.bu0305.model.dto.RouteDtos.LegsRequest;
import com.ssafy.bu0305.model.dto.RouteDtos.LegsResponse;
import com.ssafy.bu0305.model.dto.RouteDtos.OptimizeRequest;
import com.ssafy.bu0305.model.dto.RouteDtos.OptimizeResult;

/** 길 최적화 : 구간 이동 시간·경로선, 블록 안 방문 순서 최적화 */
public interface RouteService {

    LegsResponse legs(LegsRequest req);

    OptimizeResult optimize(OptimizeRequest req);
}
