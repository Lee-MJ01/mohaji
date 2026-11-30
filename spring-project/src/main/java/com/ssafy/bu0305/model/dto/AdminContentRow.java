package com.ssafy.bu0305.model.dto;

import java.time.LocalDateTime;

import lombok.Data;

/** 콘텐츠 관리 목록의 공통 행 (게시글·댓글·핫플·QnA 질문). 댓글은 title 이 내용 앞 50자, parentId 가 게시글 번호 */
@Data
public class AdminContentRow {
    private Integer id;
    private String title;
    private String userId;
    private LocalDateTime createdAt;
    private Integer parentId;
}
