package com.ssafy.bu0305.ai.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** AI 초안의 특정 일정 장소를 근처 후보로 1클릭 교체 요청 */
public record DraftSwapRequest(
        @NotNull(message = "일차를 알려 주세요.") @Min(value = 1, message = "일차가 올바르지 않아요.") Integer dayNo,
        @NotNull(message = "순서를 알려 주세요.") @Min(value = 1, message = "순서가 올바르지 않아요.") Integer seq,
        @NotNull(message = "바꿀 장소를 골라 주세요.") @Min(value = 1, message = "장소 번호가 올바르지 않아요.") Integer attractionNo) {
}
