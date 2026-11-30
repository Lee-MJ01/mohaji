package com.ssafy.bu0305.ai.prompt;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/** classpath:prompts/*.st 템플릿 보관 (Prompt 역할). 본문에는 {변수} 외의 중괄호를 쓰지 않는다 */
@Component
public class Prompts {

    private final String system;
    private final String agentSystem;
    private final String intent;
    private final String answer;

    public Prompts(@Value("classpath:prompts/system.st") Resource system,
            @Value("classpath:prompts/agent-system.st") Resource agentSystem,
            @Value("classpath:prompts/intent.st") Resource intent,
            @Value("classpath:prompts/answer.st") Resource answer) {
        this.system = read(system);
        this.agentSystem = read(agentSystem);
        this.intent = read(intent);
        this.answer = read(answer);
    }

    public String system() {
        return system;
    }

    public String agentSystem() {
        return agentSystem;
    }

    public String intent() {
        return intent;
    }

    public String answer() {
        return answer;
    }

    /** 일정 ③ 이슈 판단 프롬프트 (변수: {request} {news} {weather}) */
    public String issueJudge() {
        return """
                너는 여행 일정 도우미의 이슈 판단 단계야. 아래 자료에서만 근거를 찾고, 자료에 없는 내용은 만들지 않는다.

                여행 요청
                {request}

                최근 뉴스 (newsId|제목|요약)
                {news}

                날씨 (날짜|요약)
                {weather}

                각 항목을 판단해 issues 목록으로 답한다.
                - kind : AVOID(피할 것), RECOMMEND(추천할 것), IGNORE(여행과 무관) 중 하나
                - target : 피하거나 추천할 장소·지역·활동 이름
                - reason : 사용자에게 보여줄 한국어 한 문장, 말투는 "~요"
                - sourceType : NEWS 또는 WEATHER
                - newsId : sourceType 이 NEWS 면 위 목록의 newsId 그대로, 아니면 비워 둔다
                제공된 뉴스·날씨에 근거가 있는 항목만 쓴다.
                """;
    }

    /** 일정 ④ 일정 작성 프롬프트 (변수: {request} {candidates} {issues} {weather} {base} {retry}) */
    public String itineraryComposer() {
        return """
                너는 여행 일정 작성 도우미야. 아래 후보 목록에 있는 장소만 사용해 일정을 짠다. 목록 밖 장소는 절대 쓰지 않는다.

                여행 요청
                {request}

                후보 장소 (attractionNo|이름|유형|구군코드)
                {candidates}

                이슈 (피하기/추천)
                {issues}

                날짜별 날씨
                {weather}

                기존 일정 (수정할 때만)
                {base}

                다시 짜는 이유
                {retry}

                작성 규칙
                - 하루 관광지 4~6곳, 그리고 점심과 저녁 음식점을 후보에서 고른다.
                - 같은 장소를 두 번 쓰지 않고, 같은 날 가까운 장소끼리 묶는다.
                - time 은 "HH:mm" 24시간 형식, stayMin 은 머무는 분 수.
                - 장소마다 reason 을 한 문장으로, 말투는 "~요". 이슈에서 피하라고 한 곳은 넣지 않는다.
                - 비나 눈 같은 나쁜 날씨의 날은 실내 장소 비중을 높인다.
                - 날씨 정보가 없는 날은 장소마다 같은 후보 중 실내 대체 장소의 번호를 indoorAltNo 로 준다. 날씨가 있는 날은 비워 둔다.
                - 기존 일정이 있으면 그것을 기준으로 요청 사항만 반영해 고친다.
                - attractionNo 는 후보 목록의 번호만 쓴다.
                - 날짜 순서대로 days 를 채우고 dayNo 는 1부터 시작한다.
                """;
    }

    private static String read(Resource resource) {
        try {
            return resource.getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("프롬프트 템플릿을 읽지 못했어요: " + resource, e);
        }
    }
}
