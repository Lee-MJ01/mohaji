package com.ssafy.bu0305.config;

public final class SessionConst {

    /** 로그인한 회원 (Member, 비밀번호 제외) */
    public static final String LOGIN_MEMBER = "loginMember";

    /** 로그인한 관리자 (Member, 비밀번호 제외). 사용자 세션과 키가 달라 서로 섞이지 않는다 */
    public static final String LOGIN_ADMIN = "loginAdmin";

    private SessionConst() {
    }
}
