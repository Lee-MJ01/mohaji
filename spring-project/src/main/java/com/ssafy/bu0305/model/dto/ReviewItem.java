package com.ssafy.bu0305.model.dto;

import java.time.LocalDateTime;

import lombok.Data;

/** 장소 후기 목록의 글 하나 (장소를 태그한 게시글) */
@Data
public class ReviewItem {
    private int boardId;
    private String title;
    /** 본문 앞 100자 */
    private String excerpt;
    /** 별점 1~5, 안 남겼으면 null */
    private Integer rating;
    private String writerName;
    private LocalDateTime createdAt;
    private int commentCount;
    private int hit;
}
