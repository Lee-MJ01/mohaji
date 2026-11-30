package com.ssafy.bu0305.model.dto;

import java.util.List;

/**
 * 충전소 응답 : mock 이 true 면 샘플 데이터 (화면에 "샘플 데이터" 표시).
 * notice 는 실시간 정보를 쓸 수 있는데 샘플을 보여 줄 때의 안내 (받는 중·실패), 평소에는 null
 */
public record EvChargerResponse(boolean mock, List<EvStation> stations, String notice) {

    public EvChargerResponse(boolean mock, List<EvStation> stations) {
        this(mock, stations, null);
    }
}
