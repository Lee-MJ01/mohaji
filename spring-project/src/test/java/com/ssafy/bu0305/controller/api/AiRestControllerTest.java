package com.ssafy.bu0305.controller.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

/** AI API 검증·상태·레이트 리밋 (로컬 MySQL 필요, 키 없이 동작 — LLM 을 부르지 않는다) */
@SpringBootTest(properties = { "enjoytrip.news.auto-crawl=false", "enjoytrip.ai.api-key=",
        "enjoytrip.ai.rate-limit-per-minute=3" })
@AutoConfigureMockMvc
class AiRestControllerTest {

    @Autowired
    MockMvc mockMvc;

    private String body(String message, String mode, String tool) {
        String t = tool == null ? "" : ",\"tool\":\"" + tool + "\"";
        return "{\"message\":\"" + message + "\",\"mode\":\"" + mode + "\"" + t + "}";
    }

    @Test
    void 빈_메시지는_400과_메시지() throws Exception {
        mockMvc.perform(post("/api/ai/chat").contentType(MediaType.APPLICATION_JSON).content(body("", "PLANNER", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("질문을 입력해 주세요."));
    }

    @Test
    void 오백한자_메시지는_400()throws Exception {
        mockMvc.perform(post("/api/ai/chat").contentType(MediaType.APPLICATION_JSON)
                .content(body("가".repeat(501), "PLANNER", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("질문은 500자 이하로 입력해 주세요."));
    }

    @Test
    void 잘못된_모드는_400() throws Exception {
        mockMvc.perform(post("/api/ai/chat").contentType(MediaType.APPLICATION_JSON).content(body("안녕", "XXX", null)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 단일_모드인데_도구가_없으면_400() throws Exception {
        mockMvc.perform(post("/api/ai/chat").contentType(MediaType.APPLICATION_JSON).content(body("안녕", "SINGLE", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("단일 Tool 모드는 도구를 골라 주세요."));
    }

    @Test
    void 키가_없으면_single_agent는_안내_응답() throws Exception {
        mockMvc.perform(post("/api/ai/chat").contentType(MediaType.APPLICATION_JSON)
                .content(body("안녕", "AGENT", null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aiAvailable").value(false))
                .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("AI 도우미를 쓸 수 없어요")));
    }

    @Test
    void 관련_없는_질문은_Tool_0회와_근거_없음_답변() throws Exception {
        mockMvc.perform(post("/api/ai/chat").contentType(MediaType.APPLICATION_JSON)
                .content(body("EnjoyTrip 대표 전화번호는?", "PLANNER", null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.toolCalls.length()").value(0))
                .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("알 수 없어요")));
    }

    @Test
    void 비로그인_내_관심_지역_날씨는_Tool_0회와_건너뜀_안내() throws Exception {
        mockMvc.perform(post("/api/ai/chat").contentType(MediaType.APPLICATION_JSON)
                .content(body("내 관심 지역 날씨", "PLANNER", null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.toolCalls.length()").value(0))
                .andExpect(jsonPath("$.skippedSteps.length()").value(2))
                .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("로그인")));
    }

    @Test
    void 상태와_도구_목록() throws Exception {
        mockMvc.perform(get("/api/ai/status")).andExpect(status().isOk())
                .andExpect(jsonPath("$.aiAvailable").value(false));
        mockMvc.perform(get("/api/ai/tools")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(15))
                .andExpect(jsonPath("$[?(@.name=='getMyTaste')].key").value("member"))
                .andExpect(jsonPath("$[?(@.name=='searchAttractions')].key").value("attraction"));
    }

    @Test
    void 분당_한도를_넘으면_429() throws Exception {
        MockHttpSession session = new MockHttpSession();
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/ai/chat").session(session).contentType(MediaType.APPLICATION_JSON)
                    .content(body("안녕", "PLANNER", null))).andExpect(status().isOk());
        }
        mockMvc.perform(post("/api/ai/chat").session(session).contentType(MediaType.APPLICATION_JSON)
                .content(body("안녕", "PLANNER", null)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value("잠시 후 다시 시도해 주세요."));
    }

    @Test
    void 추천_빈_질문은_400() throws Exception {
        mockMvc.perform(post("/api/ai/recommend").contentType(MediaType.APPLICATION_JSON)
                .content("{\"query\":\"   \",\"page\":\"attractions\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("무엇을 찾는지 알려 주세요."));
    }

    @Test
    void 추천_이백한자_질문은_400() throws Exception {
        mockMvc.perform(post("/api/ai/recommend").contentType(MediaType.APPLICATION_JSON)
                .content("{\"query\":\"" + "가".repeat(201) + "\",\"page\":\"attractions\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("질문은 200자 이하로 입력해 주세요."));
    }

    @Test
    void 추천_비로그인_정상응답과_요청제한() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String payload = "{\"query\":\"부산 바다 보이는 카페\",\"page\":\"attractions\",\"limit\":4}";
        mockMvc.perform(post("/api/ai/recommend").session(session).contentType(MediaType.APPLICATION_JSON)
                .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ai").value(false))
                .andExpect(jsonPath("$.message").value("지금은 AI 대신 조건에 맞는 곳을 골랐어요."))
                .andExpect(jsonPath("$.items.length()").value(org.hamcrest.Matchers.greaterThan(0)))
                .andExpect(jsonPath("$.items.length()").value(org.hamcrest.Matchers.lessThanOrEqualTo(4)))
                .andExpect(jsonPath("$.items[0].areaCode").value(6));

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/ai/recommend").session(session).contentType(MediaType.APPLICATION_JSON)
                    .content(payload)).andExpect(status().isOk());
        }
        mockMvc.perform(post("/api/ai/recommend").session(session).contentType(MediaType.APPLICATION_JSON)
                .content(payload))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value("잠시 후 다시 시도해 주세요."));
    }

    @Test
    void 추천_여행과_무관한_질문은_장소_없이_안내() throws Exception {
        mockMvc.perform(post("/api/ai/recommend").contentType(MediaType.APPLICATION_JSON)
                .content("{\"query\":\"삼성전자 주가 알려 줘\",\"page\":\"attractions\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kind").value("OFF_TOPIC"))
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("여행 관련 질문에만")));
    }
}
