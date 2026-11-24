package com.ssafy.bu0305.exception;

/** 외부 API(날씨·충전소 등) 호출 실패 : 응답은 502 + 사용자용 메시지 */
public class ExternalApiException extends RuntimeException {

    public ExternalApiException(String message) {
        super(message);
    }

    public ExternalApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
