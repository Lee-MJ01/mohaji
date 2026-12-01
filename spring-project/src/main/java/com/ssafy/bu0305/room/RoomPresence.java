package com.ssafy.bu0305.room;

import java.util.Map;
import java.util.Set;

/** 방에 접속 중인 사람 정보. 진짜 구현은 실시간 연결 목록(RoomSocketRegistry) */
public interface RoomPresence {

    Set<String> onlineUserIds(String roomId);

    /** userId → 지금 보고 있는 계획안 번호 */
    Map<String, Integer> viewing(String roomId);
}
