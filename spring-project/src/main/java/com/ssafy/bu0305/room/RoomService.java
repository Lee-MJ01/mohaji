package com.ssafy.bu0305.room;

import java.util.List;

import com.ssafy.bu0305.room.dto.JoinPreview;
import com.ssafy.bu0305.room.dto.MemberInfo;
import com.ssafy.bu0305.room.dto.RoomSnapshot;
import com.ssafy.bu0305.room.dto.RoomSummary;

/** 방·멤버·초대·탈퇴 처리. 모든 메서드의 userId는 로그인한 사람 */
public interface RoomService {

    RoomSnapshot create(String userId, String title);

    List<RoomSummary> myRooms(String userId);

    /** 방 전체 상태. 보면서 "마지막으로 본 시각"을 갱신한다 */
    RoomSnapshot snapshot(String roomId, String userId);

    void rename(String roomId, String userId, String title);

    void delete(String roomId, String userId);

    /** 새 초대 토큰을 만들어 돌려준다 (예전 링크는 못 쓴다) */
    String resetInviteToken(String roomId, String userId);

    JoinPreview preview(String token, String userId);

    /** 입장하고 roomId를 돌려준다. 이미 멤버면 그대로 roomId만 */
    String join(String token, String userId);

    /** 멤버가 자기 친구를 링크 없이 바로 넣는다 (친구 사이만, 인원 제한은 링크와 같다) */
    MemberInfo addFriend(String roomId, String userId, String friendId);

    /** 본인이면 나가기, 남이면 방장의 내보내기 */
    void removeMember(String roomId, String requesterId, String targetId);

    void transferOwner(String roomId, String userId, String newOwnerId);

    /** 회원 탈퇴 직전 호출: 방장인 방은 넘기거나 지우고, 나머지 방은 나간 것으로 처리 */
    void handleWithdraw(String userId);
}
