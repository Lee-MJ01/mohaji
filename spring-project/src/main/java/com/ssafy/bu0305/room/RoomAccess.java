package com.ssafy.bu0305.room;

import org.springframework.stereotype.Component;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.room.dto.RoomMember;
import com.ssafy.bu0305.room.dto.TripRoom;

import lombok.RequiredArgsConstructor;

/** 방 접근 검사 공통. 없는 방과 멤버가 아닌 방은 같은 메시지로 거절해 방의 존재를 드러내지 않는다 */
@Component
@RequiredArgsConstructor
public class RoomAccess {

    public static final String NOT_ALLOWED = "들어갈 수 없는 방이에요.";
    public static final String OWNER_ONLY = "방장만 할 수 있어요.";
    public static final String MANAGER_ONLY = "방장이나 공동 방장만 할 수 있어요.";

    private final TripRoomMapper mapper;

    public TripRoom requireMember(String roomId, String userId) {
        return requireMember(roomId, userId, false);
    }

    /** lock=true 면 방 행을 잠그고 검사한다 (멤버 수·방장이 바뀌는 동작용) */
    public TripRoom requireMember(String roomId, String userId, boolean lock) {
        TripRoom room = roomId == null ? null : (lock ? mapper.findRoomForUpdate(roomId) : mapper.findRoom(roomId));
        if (room == null || userId == null || mapper.findMember(roomId, userId) == null) {
            throw ApiException.forbidden(NOT_ALLOWED);
        }
        return room;
    }

    public TripRoom requireOwner(String roomId, String userId) {
        return requireOwner(roomId, userId, false);
    }

    public TripRoom requireOwner(String roomId, String userId, boolean lock) {
        TripRoom room = requireMember(roomId, userId, lock);
        if (!userId.equals(room.getOwnerId())) {
            throw ApiException.forbidden(OWNER_ONLY);
        }
        return room;
    }

    /** 방장(OWNER) 또는 공동 방장(MANAGER)만 통과 */
    public TripRoom requireManager(String roomId, String userId) {
        return requireManager(roomId, userId, false);
    }

    public TripRoom requireManager(String roomId, String userId, boolean lock) {
        TripRoom room = roomId == null ? null : (lock ? mapper.findRoomForUpdate(roomId) : mapper.findRoom(roomId));
        RoomMember member = room == null || userId == null ? null : mapper.findMember(roomId, userId);
        if (room == null || member == null) {
            throw ApiException.forbidden(NOT_ALLOWED);
        }
        if (!userId.equals(room.getOwnerId()) && !"OWNER".equals(member.getRole()) && !"MANAGER".equals(member.getRole())) {
            throw ApiException.forbidden(MANAGER_ONLY);
        }
        return room;
    }

    /** 확정된 방은 바꿀 수 없다 (8단계 대비) */
    public TripRoom requirePlanning(TripRoom room) {
        if (!"PLANNING".equals(room.getStatus())) {
            throw ApiException.conflict("확정된 방이라 바꿀 수 없어요.");
        }
        return room;
    }
}
