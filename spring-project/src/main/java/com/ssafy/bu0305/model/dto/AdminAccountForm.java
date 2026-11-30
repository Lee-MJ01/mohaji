package com.ssafy.bu0305.model.dto;

import jakarta.validation.constraints.NotBlank;

/** 관리자 계정 발급 요청 (관리자가 임시 비밀번호를 정해 알려 준다). 형식 검증은 회원가입과 같은 규칙을 쓴다 */
public record AdminAccountForm(
        @NotBlank(message = "아이디를 입력해 주세요.") String userId,
        @NotBlank(message = "이름을 입력해 주세요.") String userName,
        @NotBlank(message = "이메일을 입력해 주세요.") String email,
        @NotBlank(message = "임시 비밀번호를 입력해 주세요.") String tempPassword) {
}
