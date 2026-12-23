package com.ssafy.bu0305.ai.scope;

import java.util.regex.Pattern;

/**
 * 질문이 여행 도우미가 다룰 내용인지 가르는 기준과 안내 문구 (대화·화면 속 추천 공용).
 * 규칙은 누가 봐도 분명한 것만 정하고, 애매하면 UNSURE 로 두어 어차피 부르는 모델이 판단하게 한다.
 */
public final class TravelScope {

    public enum Verdict {
        /** 여행과 관련된 말이 있다 */
        TRAVEL,
        /** 인사·감사만 있다 */
        SMALL_TALK,
        /** 여행과 무관한 것이 분명하다 (모델·장소 조회 없이 안내한다) */
        OFF_TOPIC,
        /** 규칙으로는 알 수 없다 */
        UNSURE
    }

    /** 대화 모델이 여행과 무관하다고 판단했을 때 답 대신 쓰는 표시. 사용자에게는 보이지 않는다 */
    public static final String OFF_TOPIC_MARK = "[여행 외 질문]";

    private static final String OFF_TOPIC_HEAD = "저는 여행 관련 질문에만 답할 수 있어요";
    public static final String OFF_TOPIC_MESSAGE = OFF_TOPIC_HEAD
            + " 😊 여행지 추천, 일정 짜기, 맛집·숙소, 날씨, 전기차 충전소처럼 여행에 필요한 걸 물어봐 주세요!";

    private static final Pattern TRAVEL = Pattern.compile(
            "여행|관광|일정|코스(?!피|닥)|계획|당일치기|\\d\\s*박|일차|숙소|숙박|호텔|펜션|리조트|캠핑|맛집|식당|카페|먹을|날씨|교통|기차|열차|KTX|SRT|버스|항공|비행기|공항"
                    + "|렌터카|주차|충전|예산|경비|준비물|짐|축제|전시|박물관|미술관|체험|바다|해변|해수욕장|산책|등산|계곡|공원|야경|전망"
                    + "|명소|핫플|나들이|데이트|드라이브|갈\\s*만한|가볼|놀러|근처|주변|곳"
                    + "|서울|부산|대구|인천|광주|대전|울산|세종|경기|강원|충북|충남|충청|전북|전남|전라|경북|경남|경상|제주"
                    + "|강릉|속초|춘천|경주|포항|전주|여수|순천|목포|통영|거제|수원|가평|단양",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern OFF_TOPIC = Pattern.compile(
            "파이썬|자바스크립트|코딩|프로그래밍|소스\\s*코드|알고리즘|컴파일|python|javascript|\\bjava\\b|\\bSQL\\b"
                    + "|주가|주식\\s*(시세|투자|추천|종목|사)|비트코인|코인\\s*(시세|투자)|로또"
                    + "|방정식|미적분|인수분해|수학\\s*문제|독후감|자소서|자기소개서|이력서",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern SMALL_TALK = Pattern.compile(
            "(안녕|안녕하세요|안녕하십니까|하이|헬로|반가워요?|반갑습니다|hi|hello"
                    + "|(정말|진짜|너무)?\\s*(고마워요?|고맙습니다|감사해요|감사합니다|땡큐|thanks?))[\\s!~.^ㅎㅋ]*",
            Pattern.CASE_INSENSITIVE);

    private TravelScope() {
    }

    public static Verdict judge(String question) {
        String q = question == null ? "" : question.strip();
        if (SMALL_TALK.matcher(q).matches()) {
            return Verdict.SMALL_TALK;
        }
        if (TRAVEL.matcher(q).find()) {
            return Verdict.TRAVEL; // 무관한 말이 섞여 있어도 여행 부분에 답해야 한다
        }
        return OFF_TOPIC.matcher(q).find() ? Verdict.OFF_TOPIC : Verdict.UNSURE;
    }

    /** 모델 답이 "여행과 무관하다"는 뜻인지. 앞선 안내 문구를 그대로 따라 쓴 답도 같은 뜻으로 본다 */
    public static boolean isOffTopicReply(String answer) {
        if (answer == null) {
            return false;
        }
        String a = answer.strip();
        return a.startsWith(OFF_TOPIC_MARK) || a.startsWith(OFF_TOPIC_HEAD);
    }
}
