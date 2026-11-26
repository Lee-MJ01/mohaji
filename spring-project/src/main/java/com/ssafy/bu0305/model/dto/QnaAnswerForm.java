package com.ssafy.bu0305.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 답변 등록·수정 요청 (관리자) */
public record QnaAnswerForm(
        @NotBlank(message = "답변을 입력해 주세요.") @Size(max = 3000, message = "답변은 3000자까지예요.") String content) {
}
