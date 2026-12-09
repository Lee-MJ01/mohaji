package com.ssafy.bu0305.room.dto;

import java.util.List;

/** 여행방 할 일 여러 개 한 번에 추가 요청 (체크리스트 템플릿용) */
public record TaskBatchRequest(List<String> titles) {
}
