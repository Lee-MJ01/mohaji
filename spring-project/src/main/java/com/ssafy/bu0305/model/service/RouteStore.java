package com.ssafy.bu0305.model.service;

import java.util.Optional;

import com.ssafy.bu0305.model.dto.RouteDtos.RouteLeg;

/** 한 번 받은 구간 경로를 오래 보관한다 (서버를 다시 켜도 같은 경로선) */
public interface RouteStore {

    Optional<RouteLeg> find(String key);

    void save(String key, RouteLeg leg);

    /** 보관하지 않는다 (테스트용) */
    RouteStore NONE = new RouteStore() {
        @Override
        public Optional<RouteLeg> find(String key) {
            return Optional.empty();
        }

        @Override
        public void save(String key, RouteLeg leg) {
            // 보관하지 않음
        }
    };
}
