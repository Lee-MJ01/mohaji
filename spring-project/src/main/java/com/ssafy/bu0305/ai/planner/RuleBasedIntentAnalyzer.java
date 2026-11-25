package com.ssafy.bu0305.ai.planner;

import java.util.List;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.ssafy.bu0305.model.dto.Sido;
import com.ssafy.bu0305.model.service.RegionService;

import lombok.RequiredArgsConstructor;

/** 키워드 규칙으로 질문을 분석 : 키가 없거나 LLM 분석이 실패했을 때 쓴다 */
@Component
@RequiredArgsConstructor
public class RuleBasedIntentAnalyzer {

    private static final Pattern SPLIT = Pattern.compile("[\\s,?!.]+");
    private static final Pattern HANGUL = Pattern.compile(".*[가-힣].*");
    private static final Pattern RAIN_SNOW = Pattern.compile("(^|\\s)(비|눈)(\\s|$|가|는|이|도|오)");

    private static final String[] PARTICLES = { "이랑", "에서", "에는", "랑", "와", "과", "의" };

    /** 키워드 후보에서 빼는 말 (이 문자열을 포함하면 장소 이름이 아니라고 본다) */
    private static final List<String> DROP = List.of("날씨", "기온", "우산", "충전", "전기차", "뉴스", "소식", "기사", "근처", "주변", "핫플",
            "추천", "알려", "해줘", "보여", "관광지", "여행지", "명소", "여행", "갈만", "가볼", "만한", "이번", "계획", "일정", "관심", "지역", "동네",
            "대표", "전화", "번호", "가격", "영업", "시간", "숙박", "호텔", "숙소", "펜션", "맛집", "음식", "식당", "축제", "공연", "쇼핑", "시장", "레포츠",
            "서핑", "스키", "박물관", "미술관", "문화", "코스");
    private static final List<String> STOPWORDS = List.of("어디", "뭐", "있어", "있나요", "어때", "좀", "그리고", "그럼", "근데");

    private final RegionService regionService;

    public TravelIntent analyze(String question) {
        String q = question == null ? "" : question.trim();
        String region = findRegion(q);
        String contentType = findContentType(q);
        String keyword = findKeyword(q);

        boolean wantWeather = containsAny(q, "날씨", "기온", "우산", "맑", "춥", "덥") || RAIN_SNOW.matcher(q).find();
        boolean wantChargers = containsAny(q, "충전", "전기차") || q.toLowerCase().contains("ev");
        boolean wantNews = containsAny(q, "뉴스", "소식", "기사");
        boolean wantNearby = containsAny(q, "근처", "주변", "핫플");
        boolean wantMyPlans = containsAny(q, "내 계획", "내 일정", "내 여행");
        boolean useMyRegion = containsAny(q, "내 관심", "관심 지역", "우리 동네", "내 지역");
        boolean wantAttractions = containsAny(q, "추천", "갈 만한", "갈만한", "가볼", "관광지", "여행지", "명소") || region != null
                || keyword != null || contentType != null;

        return new TravelIntent(region, keyword, contentType, useMyRegion, wantAttractions, wantWeather, wantChargers,
                wantNearby, wantNews, wantMyPlans);
    }

    /** sidos 이름 전체 또는 앞 2글자가 질문에 있으면 그 시도 이름 */
    private String findRegion(String q) {
        for (Sido s : regionService.getSidos()) {
            String name = s.getSidoName();
            if (q.contains(name) || (name.length() >= 2 && q.contains(name.substring(0, 2)))) {
                return name;
            }
        }
        return null;
    }

    private static String findContentType(String q) {
        if (containsAny(q, "숙박", "호텔", "숙소", "펜션")) {
            return "숙박";
        }
        if (containsAny(q, "맛집", "음식", "식당")) {
            return "음식점";
        }
        if (containsAny(q, "축제", "공연")) {
            return "축제공연행사";
        }
        if (containsAny(q, "쇼핑", "시장")) {
            return "쇼핑";
        }
        if (containsAny(q, "레포츠", "서핑", "스키")) {
            return "레포츠";
        }
        if (containsAny(q, "박물관", "미술관", "문화")) {
            return "문화시설";
        }
        if (q.contains("코스")) {
            return "여행코스";
        }
        return null;
    }

    /** 공백으로 나눈 단어 중 지역·유형·불용어를 뺀 첫 2글자 이상 한글 단어 */
    private String findKeyword(String q) {
        List<Sido> sidos = regionService.getSidos();
        for (String raw : SPLIT.split(q)) {
            String token = stripParticle(raw);
            if (token.length() < 2 || !HANGUL.matcher(token).matches() || STOPWORDS.contains(token)) {
                continue;
            }
            if (DROP.stream().anyMatch(token::contains) || isRegionToken(token, sidos)) {
                continue;
            }
            return token;
        }
        return null;
    }

    private static String stripParticle(String token) {
        for (String p : PARTICLES) {
            if (token.length() > p.length() + 1 && token.endsWith(p)) {
                return token.substring(0, token.length() - p.length());
            }
        }
        return token;
    }

    private static boolean isRegionToken(String token, List<Sido> sidos) {
        for (Sido s : sidos) {
            String name = s.getSidoName();
            String head = name.length() >= 2 ? name.substring(0, 2) : name;
            if (token.equals(name) || token.equals(head)) {
                return true;
            }
            if (token.length() == 3 && token.startsWith(head) && (token.endsWith("도") || token.endsWith("시"))) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsAny(String text, String... words) {
        for (String w : words) {
            if (text.contains(w)) {
                return true;
            }
        }
        return false;
    }
}
