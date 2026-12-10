package com.ssafy.bu0305.ai.itinerary;

import java.util.regex.Pattern;

/** 뉴스 제목을 근거 링크용으로 다듬는다: 머리표·언론사 꼬리 제거, 40자 제한 */
public final class NewsTitleCleaner {

    static final int MAX_LEN = 40;
    private static final Pattern HEAD = Pattern.compile("^(\\s*(\\[[^\\]]*\\]|【[^】]*】))+\\s*");
    private static final Pattern TAIL = Pattern.compile("\\s+[-|]\\s+[^-|]{1,20}$");

    private NewsTitleCleaner() {
    }

    public static String normalize(String title) {
        if (title == null) {
            return null;
        }
        return TAIL.matcher(HEAD.matcher(title).replaceFirst("").strip()).replaceFirst("").strip();
    }

    public static String clean(String title) {
        if (title == null) {
            return null;
        }
        String s = normalize(title);
        if (s.isEmpty()) {
            return title;
        }
        if (s.codePointCount(0, s.length()) > MAX_LEN) {
            s = s.substring(0, s.offsetByCodePoints(0, MAX_LEN)).stripTrailing() + "…";
        }
        return s;
    }
}
