package com.ssafy.bu0305.model.service;

import com.ssafy.bu0305.model.dto.AdminStats;

/** 관리자 기능 (통계 · 뉴스 수동 수집 · 관광지 관리는 이후 Step 에서 추가) */
public interface AdminService {

    AdminStats stats();
}
