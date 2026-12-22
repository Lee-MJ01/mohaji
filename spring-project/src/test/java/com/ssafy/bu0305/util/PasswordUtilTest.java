package com.ssafy.bu0305.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Locale;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.exception.ApiException;

class PasswordUtilTest {

    @Test
    void BCrypt과_이전_SHA256_비밀번호를_구분한다() {
        String password = "테스트-password";
        String bcrypt = PasswordUtil.hash(password);
        assertThat(bcrypt).startsWith("$2a$10$").hasSize(60);
        assertThat(PasswordUtil.hash(password)).isNotEqualTo(bcrypt);
        assertThat(PasswordUtil.matches(password, bcrypt)).isTrue();
        assertThat(PasswordUtil.matches("wrong", bcrypt)).isFalse();
        assertThat(PasswordUtil.matches(password, HashUtil.sha256(password).toUpperCase(Locale.ROOT))).isTrue();
        assertThat(PasswordUtil.matches(password, "!disabled")).isFalse();
        assertThat(PasswordUtil.matches(password, "$2invalid")).isFalse();
        assertThat(PasswordUtil.verifyLogin(password, null)).isFalse();
    }

    @Test
    void 비밀번호는_최소_8자와_UTF8_72바이트를_검사한다() {
        PasswordUtil.validateNew("한".repeat(24), 8);
        assertThrows(ApiException.class, () -> PasswordUtil.validateNew("한".repeat(25), 8));
        assertThrows(ApiException.class, () -> PasswordUtil.validateNew("한".repeat(7), 8));
    }
}
