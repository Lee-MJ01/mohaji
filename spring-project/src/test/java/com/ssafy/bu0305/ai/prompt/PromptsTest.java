package com.ssafy.bu0305.ai.prompt;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;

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
}
