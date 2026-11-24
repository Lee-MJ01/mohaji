package com.ssafy.bu0305.model.dto;

import java.time.LocalDateTime;

import lombok.Data;

/** 관광 뉴스 (F106) : 제목·원문 링크·출처·요약만 저장하고 본문은 저장하지 않는다 */
@Data
public class News {
    private Integer newsId;
    private String title;
    private String link;
    /** SHA-256(link) : 긴 URL 은 UNIQUE 를 걸 수 없어 해시로 중복을 막는다 */
    private String linkHash;
    private String source;
    private String summary;
    private String thumbnail;
    private String keyword;
    private Integer sidoCode;
    private String sidoName;
    private LocalDateTime publishedAt;
    private LocalDateTime crawledAt;
}
