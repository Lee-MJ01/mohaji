package com.ssafy.bu0305.ai.resource;

import java.util.ArrayList;
import java.util.List;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** 여러 Tool 결과 묶음 → 답변 프롬프트의 {resources} 로 들어갈 JSON */
public class ToolResources {

    static final int MAX_JSON_LENGTH = 4000;

    private final List<ToolResource> items = new ArrayList<>();

    public void add(ToolResource resource) {
        items.add(resource);
    }

    public List<ToolResource> items() {
        return List.copyOf(items);
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    /** JSON 으로 직렬화. 4,000자를 넘으면 뒤를 잘라 "...(생략)" 을 붙인다 */
    public String toPromptJson(JsonMapper mapper) {
        String json;
        try {
            json = mapper.writeValueAsString(items);
        } catch (JacksonException e) {
            json = "[]";
        }
        return json.length() <= MAX_JSON_LENGTH ? json : json.substring(0, MAX_JSON_LENGTH) + "...(생략)";
    }
}
