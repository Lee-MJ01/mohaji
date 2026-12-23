package com.ssafy.bu0305.ai.agent;

import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.ssafy.bu0305.ai.scope.TravelScope;

/** 사용자에게 보여 줄 도우미 답변에서 내부 초안 번호와 마크다운 강조·제목 기호를 지운다(화면은 일반 글자로 그린다). */
public final class AnswerCleaner {
    private static final Pattern TAG = Pattern.compile("\\[초안\\s*[0-9a-f-]{8,36}\\]", Pattern.CASE_INSENSITIVE);
    private static final Pattern LABEL = Pattern.compile("초안\\s*(번호|ID)\\s*[:：]?\\s*[0-9a-f-]{8,36}",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern BOLD = Pattern.compile("\\*\\*(.+?)\\*\\*|__(.+?)__");
    private static final Pattern HEADING = Pattern.compile("(?m)^#{1,6}\\s+");

    private AnswerCleaner() {
    }

    public static String clean(String answer) {
        if (answer == null) {
            return "";
        }
        String text = TAG.matcher(answer.replace(TravelScope.OFF_TOPIC_MARK, "")).replaceAll("");
        text = LABEL.matcher(text).replaceAll("");
        text = BOLD.matcher(text).replaceAll(m -> java.util.regex.Matcher.quoteReplacement(
                m.group(1) != null ? m.group(1) : m.group(2)));
        text = HEADING.matcher(text).replaceAll("");
        return text.lines()
                .map(String::strip)
                .collect(Collectors.joining("\n"))
                .replaceAll("\n{4,}", "\n\n\n")
                .strip();
    }
}
