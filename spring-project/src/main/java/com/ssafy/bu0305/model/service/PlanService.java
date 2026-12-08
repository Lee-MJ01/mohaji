package com.ssafy.bu0305.model.service;

import java.util.List;

import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.Plan;
import com.ssafy.bu0305.model.dto.PlanDetail;
import com.ssafy.bu0305.model.dto.PlanRequest;
import com.ssafy.bu0305.model.dto.PlanShowcase;

/** 여행 계획 (F104) */
public interface PlanService {

    List<Plan> mine(Member login);

    /** sort : latest(기본) / views(참여 조회 → 공개 조회 순) / likes */
    PageResponse<Plan> publicPlans(int page, int size, String sort);

    record LikeResult(boolean liked, int likeCount) {
    }

    LikeResult like(Member login, int planId);

    LikeResult unlike(Member login, int planId);

    PlanShowcase showcase();

    PageResponse<Plan> adminPlans(String keyword, int page, int size);

    void setFeatured(Member admin, int planId, boolean featured, String note);

    /** 공개 계획이거나 내 계획(관리자 포함)만 볼 수 있다. login 은 null 가능 */
    PlanDetail get(int planId, Member login);

    /** 방 멤버 검사를 통과한 호출에서만 사용한다. */
    PlanDetail getRoomPlan(int planId, Member roomOwner);
    void updateRoomPlan(Member roomOwner, int planId, PlanRequest req);

    int create(Member login, PlanRequest req);

    void update(Member login, int planId, PlanRequest req);

    void remove(Member login, int planId);

    /** 관광지 상세에서 "계획에 담기" : 마지막 Day 끝에 추가 */
    void addItem(Member login, int planId, int attractionNo);

    /**
     * 계획 복사 (가져가기). 볼 수 있는 계획(공개 · 내 계획 · 관리자)만, 비공개로 새로 만든다.
     * 블록·장소·교통편과 고른 경로·머무는 시간·고정까지 복사하고 ID·uid 는 새로. title 이 비면 "원래 제목 (복사)"
     * @return 새 planId
     */
    int copy(Member login, int planId, String title);

    /**
     * 볼 권한 확인 없이 owner 의 계획으로 복사 — <b>호출하는 쪽이 권한을 확인한다</b> (예 : 여행방 계획안을 멤버가 가져가기)
     */
    int copyFor(Member owner, int planId, String title);
}
