package com.ssafy.bu0305.room.dto;

/** 대화 보내기 요청 (길이 검사는 서비스에서) */
public record MessageRequest(String content) {
}
