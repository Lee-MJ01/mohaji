package com.ssafy.bu0305.exception;

import java.util.Map;

import org.apache.tomcat.util.http.InvalidParameterException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import lombok.extern.slf4j.Slf4j;

/** REST 컨트롤러(controller.api) 예외를 { "message": "..." } JSON 으로 바꾼다 */
@Slf4j
@RestControllerAdvice(basePackages = "com.ssafy.bu0305.controller.api")
public class ApiExceptionHandler {

    private static final String BAD_VALUE = "요청 값이 올바르지 않아요.";

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Map<String, String>> handleApi(ApiException e) {
        return ResponseEntity.status(e.getStatus()).contentType(MediaType.APPLICATION_JSON).body(Map.of("message", e.getMessage()));
    }

    /** InvalidParameterException : 주소의 % 인코딩이 깨져 톰캣이 값을 읽지 못한 경우 */
    @ExceptionHandler({ MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class,
            InvalidParameterException.class })
    public ResponseEntity<Map<String, String>> handleBadRequest(Exception e) {
        return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON).body(Map.of("message", BAD_VALUE));
    }

    @ExceptionHandler(ExternalApiException.class)
    public ResponseEntity<Map<String, String>> handleExternal(ExternalApiException e) {
        log.warn("외부 API 오류 : {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).contentType(MediaType.APPLICATION_JSON).body(Map.of("message", e.getMessage()));
    }

    /** @Valid 검증 실패 : 첫 번째 메시지만 보여 준다. 형식 변환 실패는 메시지에 내부 타입이 들어 있어 감춘다 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidation(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream().findFirst()
                .map(fe -> fe.isBindingFailure() ? BAD_VALUE : fe.getDefaultMessage()).orElse(BAD_VALUE);
        return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON).body(Map.of("message", message));
    }

    /** FK 때문에 지울 수 없는 경우 등 (DuplicateKeyException 보다 일반적인 예외) */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> handleIntegrity(DataIntegrityViolationException e) {
        log.warn("데이터 무결성 오류: {}", e.getClass().getSimpleName());
        return ResponseEntity.status(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_JSON).body(Map.of("message", "다른 데이터에서 사용 중이라 처리할 수 없어요."));
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<Map<String, String>> handleDuplicate(DuplicateKeyException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_JSON).body(Map.of("message", "이미 사용 중인 아이디 또는 이메일이에요."));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> handleEtc(Exception e) {
        // 필수 값 누락(400)·지원하지 않는 본문 형식(415)처럼 스프링이 4xx 로 정해 둔 요청 오류
        if (e instanceof ErrorResponse error && error.getStatusCode().is4xxClientError()) {
            HttpStatusCode status = error.getStatusCode();
            return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(Map.of("message", BAD_VALUE));
        }
        log.error("API 처리 중 오류: {}", e.getClass().getSimpleName());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("message", "요청을 처리하지 못했어요. 잠시 후 다시 시도해 주세요."));
    }
}
