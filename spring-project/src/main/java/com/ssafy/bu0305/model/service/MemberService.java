package com.ssafy.bu0305.model.service;

import java.util.Map;

import com.ssafy.bu0305.model.dto.Member;

/** 회원 관리 (F107) + 로그인 관리 (F108) */
public interface MemberService {

    // F107 회원 관리
    void join(Member member);

    /** 관리자 계정 발급 : 가입과 같은 검증·해시, role 은 ADMIN. 아이디·이메일 중복은 409 */
    void createAdmin(Member member);

    /** 현재 비밀번호를 확인하고 새 비밀번호(8자 이상)로 바꾼다. 틀리면 400 */
    void changePassword(String userId, String currentPw, String newPw);

    boolean existsUserId(String userId);

    Member getMember(String userId);

    /** 새 비밀번호(userPw)를 함께 바꾸려면 현재 비밀번호가 필요하다 (없거나 틀리면 400). 비밀번호를 안 바꾸면 currentPw 는 안 본다. */
    void modify(Member member, String currentPw);

    default void modify(Member member) {
        modify(member, null);
    }

    void withdraw(String userId);

    // F108 로그인 관리
    /** 아이디/비밀번호가 맞으면 비밀번호를 뺀 회원 정보, 틀리면 null */
    Member login(String userId, String userPw);

    /** 이름 + 이메일로 찾은 아이디 (일부 마스킹), 없으면 null */
    String findUserId(Member member);

    /** 아이디 + 이름 + 이메일이 맞으면 임시 비밀번호를 발급해 반환, 없으면 null */
    String resetPassword(Member member);

    /** 마이페이지 : 내 계획·핫플·게시글 수 */
    Map<String, Integer> activityCounts(String userId);
}
