package com.ssafy.bu0305.model.service;

import com.ssafy.bu0305.external.CrawlSnapshot;
import com.ssafy.bu0305.model.dto.News;
import com.ssafy.bu0305.model.dto.NewsSearch;
import com.ssafy.bu0305.model.dto.PageResponse;

/** 관광 뉴스 (F106) : 수집(스케줄·수동)과 조회 */
public interface NewsService {

    PageResponse<News> list(NewsSearch cond);

    /** 새로 저장한 기사 수를 돌려준다. 이미 수집 중이면 409 */
    int crawl();

    CrawlSnapshot crawlSnapshot();
}
