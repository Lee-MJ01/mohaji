package com.ssafy.bu0305.model.service;

import com.ssafy.bu0305.auth.Viewer;
import com.ssafy.bu0305.model.dto.ViewTarget;

/**
 * 조회수 (유튜브식 2단계, ADR-0007)
 * <ul>
 * <li>공개 조회수 hit : 권한 확인을 통과해 상세가 응답될 때. 같은 시청자·같은 대상·같은 30분 구간은 1회</li>
 * <li>참여 조회수 engaged_hit : 화면을 10초 이상 본 경우 프런트가 알림. 조회 기록 하나당 1회</li>
 * </ul>
 * 사람이 아닌 요청(Viewer.countable == false)은 세지 않는다. 작성자 본인 조회도 센다.
 */
public interface ViewCountService {

    /** 공개 조회수를 셌으면 true (호출한 쪽은 응답 DTO 의 hit 를 1 올려 준다) */
    boolean countView(ViewTarget target, int targetId, Viewer viewer);

    /** 참여 조회수를 셌으면 true. 최근 30분 안의 조회 기록이 없으면 세지 않는다 */
    boolean countEngaged(ViewTarget target, int targetId, Viewer viewer);
}
