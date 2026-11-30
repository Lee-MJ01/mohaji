package com.ssafy.bu0305.model.dto;

import jakarta.validation.constraints.NotBlank;

/** 내 비밀번호 변경 요청 */
public record AdminPasswordForm(
        @NotBlank(message = "현재 비밀번호를 입력해 주세요.") String currentPassword,
        @NotBlank(message = "새 비밀번호를 입력해 주세요.") String newPassword) {
}
