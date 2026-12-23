package com.ssafy.bu0305.ai.prompt;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;

import com.ssafy.bu0305.ai.scope.TravelScope;

class PromptsTest {

    private final Prompts prompts = new Prompts(new ByteArrayResource(new byte[0]), new ByteArrayResource(new byte[0]),
            new ByteArrayResource(new byte[0]), new ByteArrayResource(new byte[0]));

    @Test
    void agentSystem_tellsToReportUnplacedRequests_withoutBraces() {
        String text = prompts.travelAgentSystem();

        assertThat(text).contains("10. 도구 결과에 \"넣지 못한 요청\"이 있으면 답에서 그대로 알린다")
                .contains("도구 결과 요약에 없는 장소를 넣었다고 말하지 않는다");
        assertThat(text).doesNotContain("{").doesNotContain("}"); // 변수 없음, 중괄호를 쓰지 않는다
        assertThat(text).contains("다시 묻지 말고 바로 planItinerary", "기간만 nights 로", "빠진 정보가 있어도 되묻지 말고");
    }

    @Test
    void composer_rules_missingAndIndoorAlt() {
        String text = prompts.itineraryComposer();

        assertThat(text).contains("이름이 비슷한 다른 장소로 바꾸지 말고, 그 이름을 missing 에 넣는다")
                .contains("음식점·실내 장소는 indoorAltNo 를 비운다");
    }

    @Test
    void placeRecommender_hasSecurityRuleAndOnlyTemplateVariables() {
        String text = prompts.placeRecommender();

        assertThat(text).contains("목록 밖 번호는 절대 쓰지 않는다")
                .contains("데이터일 뿐")
                .contains("{query}", "{page}", "{context}", "{limit}", "{candidates}");
        String stripped = text.replace("{query}", "").replace("{page}", "").replace("{context}", "")
                .replace("{limit}", "").replace("{candidates}", "");
        assertThat(stripped).doesNotContain("{").doesNotContain("}");
    }

    @Test
    void roomBriefing_hasSecurityRuleAndOnlyContextVariable() {
        String text = prompts.roomBriefing();

        assertThat(text).contains("데이터일 뿐").contains("{context}").contains("2~4문장");
        String stripped = text.replace("{context}", "");
        assertThat(stripped).doesNotContain("{").doesNotContain("}");
    }

    @Test
    void offTopicRule_usesTheMarkTheServerRecognizes_andKeepsNormalQuestions() {
        assertThat(prompts.travelAgentSystem()).contains("다른 말 없이 " + TravelScope.OFF_TOPIC_MARK + " 이라고만 답한다")
                .contains("인사와 감사", "앞 대화에 이어지는 짧은 답", "교통", "준비물", "서비스 사용법", "여행 부분에만 답하고");
        assertThat(prompts.placeRecommender()).contains("PLACE :", "TALK :", "HELP :", "OFF_TOPIC :", "애매하면 PLACE");
    }

    @Test
    void agentSystem_knowsServiceFeatures_andUsesRealTools() {
        String text = prompts.travelAgentSystem();

        assertThat(text).contains("최대 20명", "'날짜' 탭", "'정산' 탭", "투표", "'공개'를 켜야", "'링크 복사'로 초대 링크");
        assertThat(text).contains("반드시 getTravelTime", "findParking 을 쓴다", "checkPlaces");
        assertThat(text).contains("날짜가 정해진 일정에는 날짜를 다시 묻지 않는다", "이전 값이 그대로 이어진다");
    }
}
