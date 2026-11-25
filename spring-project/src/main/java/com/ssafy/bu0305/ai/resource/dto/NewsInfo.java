package com.ssafy.bu0305.ai.resource.dto;

import com.ssafy.bu0305.model.dto.News;

/** 여행 뉴스 한 건 (제목·출처·링크) */
public record NewsInfo(String title, String source, String link, String publishedAt) {

    public static NewsInfo from(News n) {
        return new NewsInfo(n.getTitle(), n.getSource(), n.getLink(),
                n.getPublishedAt() == null ? null : n.getPublishedAt().toLocalDate().toString());
    }
}
