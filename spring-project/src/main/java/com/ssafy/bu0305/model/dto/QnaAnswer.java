package com.ssafy.bu0305.model.dto;

import java.time.LocalDateTime;

import lombok.Data;

/** QnA 답변 (관리자 작성) */
@Data
public class QnaAnswer {
    private Integer answerId;
    private Integer qnaId;
    private String userId;
    private String userName;
    private String content;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
