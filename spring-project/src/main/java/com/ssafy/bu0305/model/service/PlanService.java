package com.ssafy.bu0305.model.service;

import java.util.List;

import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.Plan;
import com.ssafy.bu0305.model.dto.PlanDetail;
import com.ssafy.bu0305.model.dto.PlanRequest;

/** 여행 계획 (F104) */
public interface PlanService {

    List<Plan> mine(Member login);

    /** sort : latest(기본) / views(참여 조회 → 공개 조회 순) */
    PageResponse<Plan> publicPlans(int page, int size, String sort);

    /** 공개 계획이거나 내 계획(관리자 포함)만 볼 수 있다. login 은 null 가능 */
    PlanDetail get(int planId, Member login);

    int create(Member login, PlanRequest req);

    void update(Member login, int planId, PlanRequest req);

    void remove(Member login, int planId);

    /** 관광지 상세에서 "계획에 담기" : 마지막 Day 끝에 추가 */
    void addItem(Member login, int planId, int attractionNo);
}
