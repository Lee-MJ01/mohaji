package com.ssafy.bu0305.model.dto;

import java.time.LocalDateTime;

import com.ssafy.bu0305.auth.OwnerIdSerializer;

import lombok.Data;
import tools.jackson.databind.annotation.JsonSerialize;

/** QnA 답변 (관리자 작성) */
@Data
public class QnaAnswer {
    private Integer answerId;
    private Integer qnaId;
    @JsonSerialize(using = OwnerIdSerializer.class)
    private String userId;
    private String userName;
    private String content;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
