package com.ssafy.bu0305.model.service;

import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.mapper.BoardMapper;
import com.ssafy.bu0305.model.mapper.HotplaceMapper;
import com.ssafy.bu0305.model.mapper.MemberMapper;
import com.ssafy.bu0305.model.mapper.PlanMapper;
import com.ssafy.bu0305.room.RoomService;
import com.ssafy.bu0305.util.PasswordUtil;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberServiceImpl implements MemberService {

    private static final Pattern ID_RULE = Pattern.compile("^[a-z0-9]{4,20}$");
    private static final Pattern EMAIL_ID_RULE = Pattern.compile("^[A-Za-z0-9._%+-]{1,50}$");
    private static final Pattern DOMAIN_RULE = Pattern.compile("^[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final int PW_MIN = 8;

    private final MemberMapper memberMapper;
    private final HotplaceMapper hotplaceMapper;
    private final PlanMapper planMapper;
    private final BoardMapper boardMapper;
    private final FileStorageService fileStorage;
    private final RoomService roomService;

    // ======================= F107 회원 관리 =======================

    @Override
    @Transactional
    public void join(Member member) {
        register(member, "USER");
    }

    @Override
    @Transactional
    public void createAdmin(Member member) {
        register(member, "ADMIN");
    }

    /** 가입·관리자 계정 발급 공통 : 같은 검증, 같은 해시. role 은 요청값이 아니라 서버가 정한다 */
    private void register(Member member, String role) {
        trim(member);
        if (member.getUserId() == null || !ID_RULE.matcher(member.getUserId()).matches()) {
            throw ApiException.badRequest("아이디는 영문 소문자와 숫자로 4~20자여야 해요.");
        }
        validatePassword(member.getUserPw());
        validateProfile(member);

        if (memberMapper.countById(member.getUserId()) > 0) {
            throw ApiException.conflict("이미 사용 중인 아이디예요.");
        }
        if (memberMapper.countByEmail(member.getEmailId(), member.getEmailDomain()) > 0) {
            throw ApiException.conflict("이미 가입된 이메일이에요.");
        }
        member.setUserPw(PasswordUtil.hash(member.getUserPw()));
        member.setRole(role);
        memberMapper.insert(member);
    }

    @Override
    @Transactional
    public void changePassword(String userId, String currentPw, String newPw) {
        String hash = memberMapper.selectPasswordHash(userId);
        if (hash == null) {
            throw ApiException.notFound("회원 정보를 찾을 수 없어요.");
        }
        if (!PasswordUtil.matches(currentPw, hash)) {
            throw ApiException.badRequest("현재 비밀번호가 맞지 않아요.");
        }
        validatePassword(newPw);
        memberMapper.updatePassword(userId, PasswordUtil.hash(newPw));
    }

    @Override
    public boolean existsUserId(String userId) {
        return userId != null && memberMapper.countById(userId.trim()) > 0;
    }

    @Override
    public Member getMember(String userId) {
        Member member = memberMapper.selectById(userId);
        if (member == null) {
            throw ApiException.notFound("회원 정보를 찾을 수 없어요.");
        }
        member.setUserPw(null);
        return member;
    }

    @Override
    @Transactional
    public void modify(Member member, String currentPw) {
        trim(member);
        validateProfile(member);

        Member current = memberMapper.selectById(member.getUserId());
        if (current == null) {
            throw ApiException.notFound("회원 정보를 찾을 수 없어요.");
        }
        boolean emailChanged = !member.getEmailId().equals(current.getEmailId())
                || !member.getEmailDomain().equals(current.getEmailDomain());
        boolean passwordChanged = member.getUserPw() != null && !member.getUserPw().isEmpty();
        // 이메일이나 비밀번호를 바꾸려면 현재 비밀번호를 먼저 확인한다 (401 은 로그인 만료로 보이므로 400)
        if ((emailChanged || passwordChanged) && (currentPw == null
                || !PasswordUtil.matches(currentPw, memberMapper.selectPasswordHash(member.getUserId())))) {
            throw ApiException.badRequest("현재 비밀번호가 맞지 않아요.");
        }
        if (emailChanged && memberMapper.countByEmail(member.getEmailId(), member.getEmailDomain()) > 0) {
            throw ApiException.conflict("이미 가입된 이메일이에요.");
        }

        // 비밀번호는 입력했을 때만 변경
        if (passwordChanged) {
            validatePassword(member.getUserPw());
            member.setUserPw(PasswordUtil.hash(member.getUserPw()));
        } else {
            member.setUserPw(null);
        }
        memberMapper.update(member);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void withdraw(String userId) {
        if (planMapper.lockLikeMember(userId) == null) {
            throw ApiException.notFound("회원 정보를 찾을 수 없어요.");
        }
        var likedPlans = planMapper.selectLikedPlanIds(userId);
        // 다른 회원의 좋아요 변경과 수 재집계를 같은 계획 행 잠금으로 맞춘다.
        likedPlans.forEach(planMapper::lockPlan);
        var likedHotplaces = hotplaceMapper.selectLikedIds(userId);
        likedHotplaces.forEach(hotplaceMapper::lockHotplace);
        // 핫플 사진 경로를 먼저 조회 → 회원 삭제(글·계획·핫플은 CASCADE) → 파일 삭제
        java.util.List<String> photos = hotplaceMapper.selectImagePathsByUser(userId);
        roomService.handleWithdraw(userId); // 여행방: 방장 넘기기·방 삭제를 회원 삭제 전에 (같은 트랜잭션)
        if (memberMapper.delete(userId) == 0) {
            throw ApiException.notFound("회원 정보를 찾을 수 없어요.");
        }
        likedPlans.forEach(planMapper::updateLikeCount);
        likedHotplaces.forEach(id -> hotplaceMapper.adjustLikeCount(id, -1));
        photos.forEach(fileStorage::delete);
    }

    // ======================= F108 로그인 관리 =======================

    @Override
    @Transactional
    public Member login(String userId, String userPw, boolean admin) {
        Member member = userId == null ? null : memberMapper.selectById(userId.trim());
        String stored = member == null ? null : member.getUserPw();
        if (!PasswordUtil.verifyLogin(userPw, stored)) {
            return null;
        }
        if (member.isAdmin() != admin) {
            if (PasswordUtil.isLegacy(stored)) {
                PasswordUtil.dummyCheck();
            }
            return null;
        }
        if (PasswordUtil.isLegacy(stored)
                && memberMapper.replacePassword(member.getUserId(), stored, PasswordUtil.hash(userPw)) == 0) {
            return null;
        }
        member.setUserPw(null);
        return member;
    }

    @Override
    public String findUserId(Member member) {
        trim(member);
        String userId = memberMapper.findUserId(member);
        return userId == null ? null : mask(userId);
    }


    @Override
    public java.util.Map<String, Integer> activityCounts(String userId) {
        return java.util.Map.of("plans", planMapper.countByUser(userId), "hotplaces", hotplaceMapper.countByUser(userId),
                "boards", boardMapper.countByUser(userId));
    }

    // ======================= 내부 =======================

    private void validatePassword(String pw) {
        PasswordUtil.validateNew(pw, PW_MIN);
    }

    private void validateProfile(Member m) {
        if (m.getUserName() == null || m.getUserName().isEmpty() || m.getUserName().length() > 30) {
            throw ApiException.badRequest("이름을 1~30자로 입력해 주세요.");
        }
        if (m.getEmailId() == null || !EMAIL_ID_RULE.matcher(m.getEmailId()).matches()
                || m.getEmailDomain() == null || !DOMAIN_RULE.matcher(m.getEmailDomain()).matches()) {
            throw ApiException.badRequest("이메일을 올바르게 입력해 주세요.");
        }
        // 구군은 시도를 골랐을 때만 저장
        if (m.getSidoCode() == null) {
            m.setGugunCode(null);
        }
    }

    private void trim(Member m) {
        if (m.getUserId() != null) m.setUserId(m.getUserId().trim());
        if (m.getUserName() != null) m.setUserName(m.getUserName().trim());
        if (m.getEmailId() != null) m.setEmailId(m.getEmailId().trim());
        if (m.getEmailDomain() != null) m.setEmailDomain(m.getEmailDomain().trim().toLowerCase());
    }

    /** 아이디 일부 가리기 : ssafy → ss***, abcdefgh → abcd**** */
    private String mask(String userId) {
        int visible = Math.max(2, userId.length() / 2);
        return userId.substring(0, visible) + "*".repeat(userId.length() - visible);
    }
}
