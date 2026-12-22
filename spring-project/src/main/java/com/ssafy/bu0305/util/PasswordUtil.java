package com.ssafy.bu0305.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import com.ssafy.bu0305.exception.ApiException;

/** 비밀번호 검증과 이전 SHA-256 형식 호환 */
public final class PasswordUtil {

    private static final BCryptPasswordEncoder ENCODER = new BCryptPasswordEncoder(10);
    private static final Pattern LEGACY = Pattern.compile("[0-9a-fA-F]{64}");
    private static final Pattern BCRYPT = Pattern.compile("\\$2[aby]?\\$\\d{2}\\$[./A-Za-z0-9]{53}");
    private static final String DUMMY_HASH = ENCODER.encode("enjoytrip-dummy-password");

    private PasswordUtil() {
    }

    public static String hash(String raw) {
        return ENCODER.encode(raw);
    }

    public static boolean isLegacy(String stored) {
        return stored != null && LEGACY.matcher(stored).matches();
    }

    public static boolean fitsBcrypt(String raw) {
        return raw != null && raw.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    public static boolean matches(String raw, String stored) {
        if (raw == null || stored == null) {
            return false;
        }
        if (isLegacy(stored)) {
            return MessageDigest.isEqual(HashUtil.sha256(raw).getBytes(StandardCharsets.US_ASCII),
                    stored.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII));
        }
        if (!fitsBcrypt(raw) || !stored.startsWith("$2") || !BCRYPT.matcher(stored).matches()) {
            return false;
        }
        try {
            return ENCODER.matches(raw, stored);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public static void dummyCheck() {
        ENCODER.matches("enjoytrip-dummy-password", DUMMY_HASH);
    }

    public static boolean verifyLogin(String raw, String stored) {
        if (!fitsBcrypt(raw) || stored == null || (!stored.startsWith("$2") && !isLegacy(stored))) {
            dummyCheck();
            return false;
        }
        boolean matched = matches(raw, stored);
        if (!matched && (!stored.startsWith("$2") || !BCRYPT.matcher(stored).matches())) {
            ENCODER.matches(raw, DUMMY_HASH);
        }
        return matched;
    }

    public static void validateNew(String raw, int minimumLength) {
        if (raw == null || raw.codePointCount(0, raw.length()) < minimumLength) {
            throw ApiException.badRequest("비밀번호는 " + minimumLength + "자 이상이어야 해요.");
        }
        if (!fitsBcrypt(raw)) {
            throw ApiException.badRequest("비밀번호는 UTF-8 기준 72바이트 이하여야 해요.");
        }
    }
}
