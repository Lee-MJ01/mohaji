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

import com.ssafy.bu0305.auth.MemberSessionRegistry;
import com.ssafy.bu0305.config.RequestBudget;
import com.ssafy.bu0305.config.RequestBudget.Quota;
import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.MemberModifyRequest;
import com.ssafy.bu0305.model.service.MemberService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

/** 회원 관리 (F107) + 아이디/비밀번호 찾기 (F108) */
@RestController
@RequestMapping("/api/members")
@RequiredArgsConstructor
public class MemberRestController {

    private final MemberService memberService;
    private final MemberSessionRegistry sessions;
    private final RequestBudget budget;

    /** 회원가입 */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> join(@RequestBody Member member, HttpServletRequest request) {
        checkMemberRequest(request);
        if (!member.isAgreedTerms()) {
            throw ApiException.badRequest("이용약관과 개인정보 처리방침에 동의해 주세요.");
        }
        memberService.join(member);
        return Map.of("message", "가입을 환영해요!");
    }

    /** 아이디 중복 확인 */
    @GetMapping("/exists")
    public Map<String, Boolean> exists(@RequestParam String userId, HttpServletRequest request) {
        checkMemberRequest(request);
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
        synchronized (sessions.accountLock(login.getUserId())) {
            requireCurrentSession(login, session);
            member.setUserId(login.getUserId()); // 본인 정보만 수정
            boolean changingPassword = member.getUserPw() != null && !member.getUserPw().isEmpty();
            memberService.modify(member, member.getCurrentPw());
            if (changingPassword) {
                sessions.revoke(login.getUserId(), session);
            }
            Member updated = memberService.getMember(login.getUserId());
            session.setAttribute(SessionConst.LOGIN_MEMBER, updated);
            return updated;
        }
    }

    @DeleteMapping("/me")
    public Map<String, String> withdraw(@SessionAttribute(SessionConst.LOGIN_MEMBER) Member login,
            HttpSession session) {
        synchronized (sessions.accountLock(login.getUserId())) {
            requireCurrentSession(login, session);
            memberService.withdraw(login.getUserId());
            sessions.revoke(login.getUserId(), null);
            session.removeAttribute(SessionConst.LOGIN_MEMBER);
        }
        return Map.of("message", "탈퇴했어요. 이용해 주셔서 고마워요.");
    }

    // ---------- 아이디 / 비밀번호 찾기 ----------

    @PostMapping("/find-id")
    public Map<String, String> findId(@RequestBody Member member, HttpServletRequest request) {
        checkMemberRequest(request);
        String userId = memberService.findUserId(member);
        if (userId == null) {
            throw ApiException.notFound("입력한 정보와 일치하는 회원이 없어요.");
        }
        return Map.of("userId", userId);
    }

    @PostMapping("/find-pw")
    public Map<String, String> findPw() {
        throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                "지금은 비밀번호 찾기를 제공하지 않아요. 로그인한 상태에서는 마이페이지에서 바꿀 수 있어요.");
    }

    private void checkMemberRequest(HttpServletRequest request) {
        if (!budget.tryAcquire(Quota.minute("member-public", request.getRemoteAddr(), 20))) {
            throw ApiException.tooManyRequests("요청이 많아요. 잠시 후 다시 시도해 주세요.");
        }
    }

    private static void requireCurrentSession(Member login, HttpSession session) {
        if (!(session.getAttribute(SessionConst.LOGIN_MEMBER) instanceof Member current)
                || !login.getUserId().equals(current.getUserId())) {
            throw ApiException.unauthorized("로그인이 필요합니다.");
        }
    }
}
