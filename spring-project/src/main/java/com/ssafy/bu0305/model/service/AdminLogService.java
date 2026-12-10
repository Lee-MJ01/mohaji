package com.ssafy.bu0305.model.service;

import java.util.List;

import com.ssafy.bu0305.model.dto.AdminLog;
import com.ssafy.bu0305.model.dto.Member;

/** 관리 기록 (감사 로그) : 누가·언제·무엇을 바꿨나 */
public interface AdminLogService {

    String NOTICE_CREATE = "NOTICE_CREATE";
    String NOTICE_UPDATE = "NOTICE_UPDATE";
    String NOTICE_DELETE = "NOTICE_DELETE";
    String ANSWER_CREATE = "ANSWER_CREATE";
    String ANSWER_UPDATE = "ANSWER_UPDATE";
    String ANSWER_DELETE = "ANSWER_DELETE";
    String BOARD_DELETE = "BOARD_DELETE";
    String COMMENT_DELETE = "COMMENT_DELETE";
    String HOTPLACE_DELETE = "HOTPLACE_DELETE";
    String QNA_DELETE = "QNA_DELETE";
    String ATTRACTION_CREATE = "ATTRACTION_CREATE";
    String ATTRACTION_UPDATE = "ATTRACTION_UPDATE";
    String ATTRACTION_DELETE = "ATTRACTION_DELETE";
    String NEWS_CRAWL = "NEWS_CRAWL";
    String BRIEFING_RUN = "BRIEFING_RUN";
    String BRIEFING_LIST = "BRIEFING_LIST";
    String BRIEFING_DOWNLOAD = "BRIEFING_DOWNLOAD";
    String ACCOUNT_CREATE = "ACCOUNT_CREATE";
    String PASSWORD_CHANGE = "PASSWORD_CHANGE";
    String PLAN_FEATURED = "PLAN_FEATURED";

    /** 한 줄 기록. 호출한 서비스의 트랜잭션에 합류한다. summary 는 200자, targetId 는 40자로 자른다 */
    void record(Member admin, String action, String targetType, Object targetId, String summary);

    /** 최근 기록 (limit 1~100) */
    List<AdminLog> recent(int limit);
}
