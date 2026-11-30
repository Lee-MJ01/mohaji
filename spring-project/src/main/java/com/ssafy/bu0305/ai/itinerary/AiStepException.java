package com.ssafy.bu0305.ai.itinerary;

/** 일정 AI 단계 실패(호출 오류·빈 결과·해석 불가·AI 사용 불가). 호출 쪽이 간단 모드 등으로 전환한다. */
public class AiStepException extends RuntimeException {

    public AiStepException(String message) {
        super(message);
    }

    public AiStepException(String message, Throwable cause) {
        super(message, cause);
    }
}
