package com.ssafy.bu0305.ai.tool;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.ai.chat.model.ToolContext;

import com.ssafy.bu0305.ai.resource.ToolTrace;
import com.ssafy.bu0305.model.dto.Sido;

/** ToolContext 키와 Tool 공통 헬퍼 */
public final class AiToolSupport {

    public static final String TRACE = "trace";
    public static final String LOGIN_USER_ID = "loginUserId";
    public static final String STEPS = "steps";
    public static final String DRAFTS = "drafts";
    public static final String CONVERSATION_ID = "conversationId";
    public static final String DRAFT_HOLDER = "draftHolder";

    private AiToolSupport() {
    }

    /** ctx 가 null 이거나 trace 가 없으면 새 ToolTrace (단위 테스트 편의) */
    public static ToolTrace trace(ToolContext ctx) {
        if (ctx != null && ctx.getContext().get(TRACE) instanceof ToolTrace t) {
            return t;
        }
        return new ToolTrace();
    }

    /** 사용자 화면용 진행 문구 ("~요"). 대화 스트림이 아니면 아무 일도 하지 않는다. 내부 기록은 ToolTrace 가 따로 한다 */
    public static void step(ToolContext ctx, String text) {
        if (ctx != null && ctx.getContext().get(STEPS) instanceof com.ssafy.bu0305.ai.itinerary.StepListener s) {
            try {
                s.step(text);
            } catch (RuntimeException e) {
                // 진행 알림 실패가 도구 실행을 막지 않는다
            }
        }
    }

    /** 세션의 로그인 아이디 (LLM 이 정하는 값이 아니다). 없으면 null */
    public static String loginUserId(ToolContext ctx) {
        if (ctx != null && ctx.getContext().get(LOGIN_USER_ID) instanceof String id && !id.isBlank()) {
            return id;
        }
        return null;
    }

    /** null 값을 허용하는 입력 기록용 Map (Map.of 는 null 을 못 넣는다) */
    public static Map<String, Object> args(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return map;
    }

    /** 서울·부산·강원·제주처럼 말해도 시도 코드로 : 이름이 같거나 앞 2글자가 같으면 매칭. 없으면 null */
    public static Integer matchSidoCode(String region, List<Sido> sidos) {
        if (region == null || region.isBlank() || sidos == null) {
            return null;
        }
        String r = region.trim();
        for (Sido s : sidos) {
            if (s.getSidoName().equals(r)) {
                return s.getSidoCode();
            }
        }
        if (r.length() < 2) {
            return null;
        }
        String head = r.substring(0, 2);
        for (Sido s : sidos) {
            if (s.getSidoName().startsWith(head)) {
                return s.getSidoCode();
            }
        }
        return null;
    }

    /** 숙박·쇼핑·축제·음식점 등 → contenttypes 코드 (음식점/맛집 = 39). 없으면 null */
    public static Integer matchContentType(String type) {
        if (type == null || type.isBlank()) {
            return null;
        }
        String t = type.trim();
        if (containsAny(t, "숙박", "호텔", "숙소", "펜션", "모텔")) {
            return 32;
        }
        if (containsAny(t, "음식", "맛집", "식당", "레스토랑")) {
            return 39;
        }
        if (containsAny(t, "축제", "공연", "행사")) {
            return 15;
        }
        if (containsAny(t, "쇼핑", "시장")) {
            return 38;
        }
        if (containsAny(t, "레포츠", "서핑", "스키")) {
            return 28;
        }
        if (containsAny(t, "문화", "박물관", "미술관")) {
            return 14;
        }
        if (t.contains("코스")) {
            return 25;
        }
        if (t.contains("관광")) {
            return 12;
        }
        return null;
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
