package com.ssafy.bu0305.room;

import java.util.List;
import java.util.Map;

import com.ssafy.bu0305.room.dto.RoomPermissionRequest;

/** 여행방 공동 방장 권한 요청·해제 및 재촉하기 */
public interface RoomPermissionService {

    RoomPermissionRequest requestPermission(String roomId, String userId);

    List<RoomPermissionRequest> listPendingRequests(String roomId, String userId);

    boolean hasPendingRequest(String roomId, String userId);

    Map<String, Object> approveRequest(String roomId, String userId, long requestId);

    /** 방장·공동 방장이 요청 없이 같은 방 편집자를 공동 방장으로 직접 지정 */
    Map<String, Object> appointManager(String roomId, String userId, String targetUserId);

    Map<String, Object> rejectRequest(String roomId, String userId, long requestId);

    Map<String, Object> revokeManager(String roomId, String userId, String targetUserId);

    void nudge(String roomId, String userId, String topic);

    /** 재촉 항목별 남은 대기 시간(초). 쿨다운 중이 아닌 항목은 포함되지 않는다 */
    Map<String, Long> nudgeCooldowns(String roomId, String userId);
}
