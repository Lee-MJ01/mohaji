package com.ssafy.bu0305.auth;

import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.mapper.MemberMapper;
import com.ssafy.bu0305.util.PasswordUtil;

import lombok.RequiredArgsConstructor;

/** 운영 시작 전에 SQL 시연 비밀번호가 남아 있는 계정을 보호한다. */
@Component
@Profile("prod")
@RequiredArgsConstructor
public class SeedAccountGuard implements SmartInitializingSingleton {

    private static final List<String> SEED_PASSWORDS =
            List.of("admin1234", "ssafy", "traveler1234", "seaview1234", "sample1234");

    private final MemberMapper members;

    @Value("${ADMIN_INITIAL_PASSWORD:}")
    private String adminInitialPassword;

    @Override
    public void afterSingletonsInstantiated() {
        String after = "";
        while (true) {
            List<Member> page = members.selectSeedCandidates(after);
            if (page.isEmpty()) {
                return;
            }
            for (Member member : page) {
                if (SEED_PASSWORDS.stream().anyMatch(pw -> PasswordUtil.matches(pw, member.getUserPw()))) {
                    members.replacePassword(member.getUserId(), member.getUserPw(), replacement(member));
                }
            }
            after = page.getLast().getUserId();
        }
    }

    private String replacement(Member member) {
        if (member.isAdmin() && PasswordUtil.fitsBcrypt(adminInitialPassword)
                && adminInitialPassword.codePointCount(0, adminInitialPassword.length()) >= 12) {
            return PasswordUtil.hash(adminInitialPassword);
        }
        return "!" + UUID.randomUUID();
    }
}
