package com.ssafy.bu0305.ai.planner;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.ai.chat.model.ToolContext;

import com.ssafy.bu0305.ai.resource.ToolResources;
import com.ssafy.bu0305.ai.resource.ToolTrace;
import com.ssafy.bu0305.ai.resource.dto.AttractionInfo;
import com.ssafy.bu0305.ai.tool.AiToolSupport;

/** 단계 간 값 전달 ("앞 Tool 결과를 다음 Tool 입력으로"의 실체) */
public class ExecutionContext {

    private final TravelIntent intent;
    private final String loginUserId; // null 가능
    private final ToolTrace trace = new ToolTrace();
    private final ToolResources resources = new ToolResources();
    private final List<String> skipped = new ArrayList<>();
    private String region; // 처음엔 intent.region, MY_PROFILE 뒤에는 sidoName
    private AttractionInfo anchor; // SEARCH_ATTRACTIONS 첫 결과 → 좌표·번호

    private ExecutionContext(TravelIntent intent, String loginUserId) {
        this.intent = intent;
        this.loginUserId = loginUserId;
        this.region = intent.region();
    }

    public static ExecutionContext start(TravelIntent intent, String loginUserId) {
        return new ExecutionContext(intent, loginUserId);
    }

    /** Tool 메서드에 넘길 ToolContext : 실행 기록 수집기와 (로그인 시) 세션 아이디 */
    public ToolContext toolContext() {
        Map<String, Object> map = new HashMap<>();
        map.put(AiToolSupport.TRACE, trace);
        if (loginUserId != null) {
            map.put(AiToolSupport.LOGIN_USER_ID, loginUserId);
        }
        return new ToolContext(map);
    }

    public TravelIntent intent() {
        return intent;
    }

    public ToolTrace trace() {
        return trace;
    }

    public ToolResources resources() {
        return resources;
    }

    public List<String> skipped() {
        return skipped;
    }

    public String region() {
        return region;
    }

    public void setRegion(String region) {
        this.region = region;
    }

    public AttractionInfo anchor() {
        return anchor;
    }

    public void setAnchor(AttractionInfo anchor) {
        this.anchor = anchor;
    }
}
