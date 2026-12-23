package com.ssafy.bu0305.ai.scope;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.ssafy.bu0305.ai.scope.TravelScope.Verdict;

class TravelScopeTest {

    @ParameterizedTest
    @ValueSource(strings = { "파이썬으로 정렬 코드 짜 줘", "삼성전자 주가 알려 줘", "코스피 주식 종목 골라 줘", "비트코인 살까?", "로또 번호 뽑아 줘",
            "이 방정식 풀어 줘", "자소서 첨삭해 줘", "JavaScript 배열 설명해 줘" })
    void clearlyUnrelated_isOffTopic(String question) {
        assertThat(TravelScope.judge(question)).isEqualTo(Verdict.OFF_TOPIC);
    }

    @ParameterizedTest
    @ValueSource(strings = { "안녕", "안녕하세요!", "고마워", "정말 고마워요 ㅎㅎ", "감사합니다~" })
    void greetingAndThanks_areSmallTalk(String question) {
        assertThat(TravelScope.judge(question)).isEqualTo(Verdict.SMALL_TALK);
    }

    @ParameterizedTest
    @ValueSource(strings = { "부산", "2박 3일", "이번 주말 강릉 날씨 어때?", "서울에서 부산까지 KTX로 얼마나 걸려?", "여수 맛집", "제주 숙소 예산 얼마야?",
            "여름 여행 준비물", "전기차 충전소 찾아 줘", "수학여행으로 갈 만한 데", "여행방은 어떻게 만들어요?",
            // 여행과 무관한 말이 섞여도 여행 부분에 답해야 한다
            "부산 2박 3일 짜 주고 파이썬 코드도 짜 줘", "자소서 쓰기 좋은 카페", "제주에서 코딩하며 지낼 숙소" })
    void travelQuestions_areNeverBlockedByRules(String question) {
        assertThat(TravelScope.judge(question)).isEqualTo(Verdict.TRAVEL);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "더 싼 데로", "응 그걸로 해 줘", "초대 코드는 어디서 봐?", "주식 말고 분식", "된장찌개 끓이는 법", "안녕 뭐 할 수 있어?" })
    void ambiguous_isLeftToTheModel(String question) {
        assertThat(TravelScope.judge(question)).isEqualTo(Verdict.UNSURE);
    }

    @Test
    void offTopicReply_isTheMarkOrARepeatedGuide() {
        assertThat(TravelScope.isOffTopicReply(" [여행 외 질문] ")).isTrue();
        assertThat(TravelScope.isOffTopicReply(TravelScope.OFF_TOPIC_MESSAGE)).isTrue();
        assertThat(TravelScope.isOffTopicReply("부산은 맑아요. 코드는 여행 질문이 아니라 도와드릴 수 없어요.")).isFalse();
        assertThat(TravelScope.isOffTopicReply(null)).isFalse();
    }
}
