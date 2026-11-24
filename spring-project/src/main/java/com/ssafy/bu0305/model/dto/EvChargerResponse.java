package com.ssafy.bu0305.model.dto;

import java.util.List;

/** 충전소 응답 : mock 이 true 면 샘플 데이터 (화면에 "샘플 데이터" 표시) */
public record EvChargerResponse(boolean mock, List<EvStation> stations) {
}
