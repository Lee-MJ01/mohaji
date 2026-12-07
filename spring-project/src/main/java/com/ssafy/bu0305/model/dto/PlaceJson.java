package com.ssafy.bu0305.model.dto;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** 출발지·귀가지 위치 ↔ DB JSON 문자열 (plans.origin · return_to). 깨진 값은 null */
public final class PlaceJson {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private PlaceJson() {
    }

    public static String write(CustomPlace p) {
        return p == null ? null : JSON.writeValueAsString(p);
    }

    public static CustomPlace read(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return JSON.readValue(s, CustomPlace.class);
        } catch (JacksonException e) {
            return null;
        }
    }
}
