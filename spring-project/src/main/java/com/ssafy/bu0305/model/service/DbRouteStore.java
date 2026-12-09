package com.ssafy.bu0305.model.service;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.ssafy.bu0305.model.dto.RouteDtos.RouteLeg;
import com.ssafy.bu0305.model.mapper.RouteCacheMapper;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

/** route_cache 테이블에 경로 JSON 을 보관한다. DB 가 실패해도 길찾기는 계속한다 (카카오로) */
@Slf4j
@Component
public class DbRouteStore implements RouteStore {

    private final RouteCacheMapper mapper;
    private final JsonMapper json;

    public DbRouteStore(RouteCacheMapper mapper, JsonMapper json) {
        this.mapper = mapper;
        this.json = json;
    }

    @Override
    public Optional<RouteLeg> find(String key) {
        try {
            String body = mapper.find(key);
            return body == null ? Optional.empty() : Optional.of(json.readValue(body, RouteLeg.class));
        } catch (RuntimeException e) {
            log.warn("저장된 경로 읽기 실패 ({}): {}", key, e.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public void save(String key, RouteLeg leg) {
        if (leg == null || leg.estimated()) {
            return;
        }
        try {
            mapper.insert(key, json.writeValueAsString(leg));
        } catch (RuntimeException e) {
            log.warn("경로 저장 실패 ({}): {}", key, e.getMessage());
        }
    }
}
