package com.ssafy.bu0305.controller.api;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;

import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.MemberModifyRequest;
import com.ssafy.bu0305.model.service.MemberService;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

/** 회원 관리 (F107) + 아이디/비밀번호 찾기 (F108) */
@RestController
@RequestMapping("/api/members")
@RequiredArgsConstructor
public class MemberRestController {

    private final MemberService memberService;

    /** 회원가입 */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> join(@RequestBody Member member) {
        memberService.join(member);
        return Map.of("message", "가입을 환영해요!");
    }

    /** 아이디 중복 확인 */
    @GetMapping("/exists")
    public Map<String, Boolean> exists(@RequestParam String userId) {
        return Map.of("exists", memberService.existsUserId(userId));
    }

    // ---------- 내 정보 (LoginInterceptor 가 로그인 확인) ----------

    @GetMapping("/me")
    public Member me(@SessionAttribute(SessionConst.LOGIN_MEMBER) Member login) {
        return memberService.getMember(login.getUserId());
    }

    /** 마이페이지 태그용 : 내 계획·핫플·게시글 수 */
    @GetMapping("/me/stats")
    public Map<String, Integer> stats(@SessionAttribute(SessionConst.LOGIN_MEMBER) Member login) {
        return memberService.activityCounts(login.getUserId());
    }

    @PutMapping("/me")
    public Member modify(@SessionAttribute(SessionConst.LOGIN_MEMBER) Member login,
            @RequestBody MemberModifyRequest member, HttpSession session) {
        member.setUserId(login.getUserId()); // 본인 정보만 수정
        memberService.modify(member, member.getCurrentPw());
        Member updated = memberService.getMember(login.getUserId());
        session.setAttribute(SessionConst.LOGIN_MEMBER, updated); // 헤더의 이름 등 세션 정보 갱신
        return updated;
    }

    @DeleteMapping("/me")
    public Map<String, String> withdraw(@SessionAttribute(SessionConst.LOGIN_MEMBER) Member login,
            HttpSession session) {
        memberService.withdraw(login.getUserId());
        session.removeAttribute(SessionConst.LOGIN_MEMBER); // 관리자 세션은 건드리지 않는다
        return Map.of("message", "탈퇴했어요. 이용해 주셔서 고마워요.");
    }

    // ---------- 아이디 / 비밀번호 찾기 ----------

    @PostMapping("/find-id")
    public Map<String, String> findId(@RequestBody Member member) {
        String userId = memberService.findUserId(member);
        if (userId == null) {
            throw ApiException.notFound("입력한 정보와 일치하는 회원이 없어요.");
        }
        return Map.of("userId", userId);
    }

    @PostMapping("/find-pw")
    public Map<String, String> findPw(@RequestBody Member member) {
        String temp = memberService.resetPassword(member);
        if (temp == null) {
            throw ApiException.notFound("입력한 정보와 일치하는 회원이 없어요.");
        }
        return Map.of("tempPassword", temp);
    }
}
