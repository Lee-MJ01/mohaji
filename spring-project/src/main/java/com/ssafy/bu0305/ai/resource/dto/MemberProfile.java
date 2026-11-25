package com.ssafy.bu0305.ai.resource.dto;

/** 로그인 회원 프로필 : 아이디·이메일·비밀번호·권한은 LLM 에 주지 않는다 */
public record MemberProfile(String userName, String sidoName, String gugunName, Integer sidoCode) {
}
