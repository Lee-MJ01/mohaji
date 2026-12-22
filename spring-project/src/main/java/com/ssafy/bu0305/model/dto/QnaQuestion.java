package com.ssafy.bu0305.model.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.ssafy.bu0305.auth.OwnerIdSerializer;

import lombok.Data;
import tools.jackson.databind.annotation.JsonSerialize;

/** QnA 질문 (F115). status 는 조회 시 계산(답변 수 > 0 이면 ANSWERED) */
@Data
public class QnaQuestion {
    private Integer qnaId;
    @JsonSerialize(using = OwnerIdSerializer.class)
    private String userId;
    private String userName;
    private String title;
    private String content;
    private Boolean isSecret;
    private int hit;
    /** 참여 조회수 (10초 이상 읽음) */
    private int engagedHit;
    private int answerCount;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    /** 상세에서만 채운다 */
    private List<QnaAnswer> answers;
}
