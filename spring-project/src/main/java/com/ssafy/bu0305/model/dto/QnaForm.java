package com.ssafy.bu0305.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 질문 등록·수정 요청 */
public record QnaForm(
        @NotBlank(message = "제목을 입력해 주세요.") @Size(max = 100, message = "제목은 100자까지예요.") String title,
        @NotBlank(message = "내용을 입력해 주세요.") @Size(max = 3000, message = "내용은 3000자까지예요.") String content,
        Boolean secret) {
}
