package com.ssafy.bu0305.ai.agent;

import java.util.regex.Pattern;

/** AI 가 일정·추천 이유를 가끔 일본어·중국어로 쓴다("二日目の宿泊先として …"). 그런 문장은 정해 둔 한국어 문장으로 바꾼다. */
public final class KoreanText {

    private static final Pattern PARENS = Pattern.compile("[(\\[（][^)\\]）]*[)\\]）]");
    /** 가나가 있거나, 괄호 밖에 한자가 두 글자 이상 이어진 문장. "佛國寺"처럼 괄호 안에 적은 한자 이름은 괜찮다 */
    private static final Pattern FOREIGN = Pattern.compile("[\\p{IsHiragana}\\p{IsKatakana}\\p{IsCyrillic}\\p{IsThai}\\p{IsArabic}]|\\p{IsHan}{2,}");
    /** 마침표·물음표·느낌표 뒤 빈칸이나 줄바꿈까지를 한 문장으로 본다 */
    private static final Pattern SENTENCE = Pattern.compile("[^\\n]*?(?:[.!?](?=\\s)[ \\t]*\\n?|\\n|$)");
    private static final Pattern HANGUL = Pattern.compile("[가-힣]");

    private KoreanText() {
    }

    /** 한국어 문장이면 그대로, 비었으면 그대로(부르는 쪽 기본값을 쓴다), 다른 언어가 섞였으면 fallback */
    public static String orElse(String text, String fallback) {
        return text == null || text.isBlank() || isKorean(text) ? text : fallback;
    }

    /** 답변에서 일본어·러시아어 등이 섞인 문장만 뺀다("Дates are still 미정이라 …"). 남는 문장이 없으면 원래 답을 둔다 */
    static String dropForeignSentences(String answer) {
        if (!FOREIGN.matcher(PARENS.matcher(answer).replaceAll("")).find()) {
            return answer;
        }
        StringBuilder out = new StringBuilder();
        java.util.regex.Matcher m = SENTENCE.matcher(answer);
        while (m.find()) {
            String sentence = m.group();
            if (!FOREIGN.matcher(PARENS.matcher(sentence).replaceAll("")).find()) {
                out.append(sentence);
            } else if (sentence.endsWith("\n")) {
                out.append('\n');
            }
        }
        return out.toString().isBlank() ? answer : out.toString();
    }

    public static boolean isKorean(String text) {
        return HANGUL.matcher(text).find() && !FOREIGN.matcher(PARENS.matcher(text).replaceAll("")).find();
    }
}
