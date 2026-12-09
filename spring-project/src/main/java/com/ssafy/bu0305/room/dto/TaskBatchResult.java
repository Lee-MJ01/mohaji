package com.ssafy.bu0305.room.dto;

import java.util.List;

/** 여행방 할 일 일괄 추가 응답 */
public record TaskBatchResult(List<RoomTask> added, int skippedCount) {
}
