package com.ssafy.bu0305.model.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** 한국환경공단 충전기 한 대의 원본 정보 (getChargerInfo 응답 항목, 필요한 필드만) */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RawCharger(String statId, String statNm, String chgerId, String chgerType, String addr,
        String lat, String lng, String useTime, String busiNm, String stat, String statUpdDt) {
}
