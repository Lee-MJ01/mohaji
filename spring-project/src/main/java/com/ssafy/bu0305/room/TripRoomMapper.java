package com.ssafy.bu0305.room;

import java.time.LocalDate;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.bu0305.room.dto.ProposalBrief;
import com.ssafy.bu0305.room.dto.RoomAvailability;
import com.ssafy.bu0305.room.dto.RoomMember;
import com.ssafy.bu0305.room.dto.RoomMessage;
import com.ssafy.bu0305.room.dto.RoomPermissionRequest;
import com.ssafy.bu0305.room.dto.RoomTask;
import com.ssafy.bu0305.room.dto.RoomWish;
import com.ssafy.bu0305.room.dto.RoomSummary;
import com.ssafy.bu0305.room.dto.TripRoom;

/** 여행방 매퍼 (방·멤버·대화·날짜·찜·할 일) */
@Mapper
public interface TripRoomMapper {

    int insertRoom(TripRoom room);

    TripRoom findRoom(@Param("roomId") String roomId);

    /** 입장 인원 확인처럼 동시에 바뀌면 안 되는 곳에서 방 행을 잠근다 */
    TripRoom findRoomForUpdate(@Param("roomId") String roomId);

    TripRoom findRoomByToken(@Param("token") String token);

    /**
     * 방 정보 수정. title·status는 값이 있을 때만 바꾸고,
     * 날짜 후보 기간·여행 날짜·예산은 플래그가 true일 때 (null이어도) room 값으로 바꾼다.
     */
    int updateRoom(@Param("room") TripRoom room, @Param("setWindow") boolean setWindow,
            @Param("setTrip") boolean setTrip, @Param("setBudget") boolean setBudget);

    int updateInviteToken(@Param("roomId") String roomId, @Param("token") String token);

    @org.apache.ibatis.annotations.Update("UPDATE plans p JOIN room_proposals rp ON rp.plan_id=p.plan_id SET p.user_id=#{ownerId} WHERE rp.room_id=#{roomId}")
    int transferProposalPlans(@Param("roomId") String roomId, @Param("ownerId") String ownerId);

    @org.apache.ibatis.annotations.Delete("DELETE p FROM plans p JOIN room_proposals rp ON rp.plan_id=p.plan_id WHERE rp.room_id=#{roomId}")
    int deleteProposalPlans(@Param("roomId") String roomId);

    @org.apache.ibatis.annotations.Update("UPDATE plans p JOIN room_proposals rp ON rp.plan_id=p.plan_id SET p.start_date=COALESCE(#{start}, DATE(p.created_at)), p.end_date=DATE_ADD(COALESCE(#{start},DATE(p.created_at)), INTERVAL (rp.day_count - 1) DAY) WHERE rp.room_id=#{roomId}")
    int alignProposalDates(@Param("roomId") String roomId,@Param("start") LocalDate start);

    @org.apache.ibatis.annotations.Update("UPDATE plans p JOIN room_proposals rp ON rp.plan_id=p.plan_id SET p.budget=COALESCE(#{budget}, 0) WHERE rp.room_id=#{roomId}")
    int alignProposalBudgets(@Param("roomId") String roomId, @Param("budget") Integer budget);

    int updateOwner(@Param("roomId") String roomId, @Param("ownerId") String ownerId);

    /** 대화·변경이 있을 때 호출 (새 소식 표시용) */
    int touchActivity(@Param("roomId") String roomId);

    int deleteRoom(@Param("roomId") String roomId);

    /** joinedAt이 null이면 DB 현재 시각(밀리초) */
    int insertMember(RoomMember member);

    RoomMember findMember(@Param("roomId") String roomId, @Param("userId") String userId);

    /** 들어온 순서 */
    List<RoomMember> listMembers(@Param("roomId") String roomId);

    int countMembers(@Param("roomId") String roomId);

    /** 방장으로 있는 방 개수 */
    int countOwnedRooms(@Param("userId") String userId);

    int deleteMember(@Param("roomId") String roomId, @Param("userId") String userId);

    int updateRole(@Param("roomId") String roomId, @Param("userId") String userId, @Param("role") String role);

    /** 방 스냅샷을 볼 때 호출 */
    int touchLastSeen(@Param("roomId") String roomId, @Param("userId") String userId);

    /** 최근 활동순 */
    List<RoomSummary> listMyRooms(@Param("userId") String userId);

    List<String> listRoomIdsOwnedBy(@Param("userId") String userId);

    /** exceptUserId를 뺀 가장 먼저 들어온 멤버, 없으면 null */
    RoomMember findEarliestOtherMember(@Param("roomId") String roomId, @Param("exceptUserId") String exceptUserId);

    /** 초대 토큰으로 방 행을 잠그며 찾는다 (입장 동시성 제어: 잠금 읽기라 이후 읽기가 최신 상태를 본다) */
    TripRoom findRoomByTokenForUpdate(@Param("token") String token);

    /** 나간 사람의 가능한 날 삭제 */
    int deleteAvailabilityByUser(@Param("roomId") String roomId, @Param("userId") String userId);

    /** 나간 사람이 누른 찜 좋아요 삭제 */
    int deleteLikesByUser(@Param("roomId") String roomId, @Param("userId") String userId);

    /** 나간 사람이 맡던 할 일의 담당자를 비운다 */
    int clearTaskAssignee(@Param("roomId") String roomId, @Param("userId") String userId);

    List<RoomAvailability> listAvailability(@Param("roomId") String roomId);

    /** 찜 목록 (likedByMe는 userId 기준) */
    List<RoomWish> listWishes(@Param("roomId") String roomId, @Param("userId") String userId);

    /** D8: 카카오 장소 확장 컬럼 포함 찜 목록 */
    List<RoomWish> listWishesExtended(@Param("roomId") String roomId, @Param("userId") String userId);

    /** 27_wishes_and_bookmarks.sql 적용 여부 확인 (0이면 기존 컬럼만 조회) */
    int countCustomWishColumn();

    List<RoomTask> listTasks(@Param("roomId") String roomId);

    /** messageId 내림차순(최신 먼저). before가 있으면 그보다 오래된 것만 */
    List<RoomMessage> listMessages(@Param("roomId") String roomId, @Param("before") Long before,
            @Param("limit") int limit);

    int insertMessage(RoomMessage message);

    RoomMessage findMessage(@Param("messageId") Long messageId);

    // ---------- 날짜 맞추기 ----------

    /** days 는 비어 있으면 안 된다 (호출하는 쪽에서 확인) */
    int insertAvailability(@Param("roomId") String roomId, @Param("userId") String userId,
            @Param("days") List<LocalDate> days);

    /** 후보 기간 [start, end] 밖의 가능한 날 삭제 */
    int deleteAvailabilityOutside(@Param("roomId") String roomId, @Param("start") LocalDate start,
            @Param("end") LocalDate end);

    // ---------- 찜 ----------

    int insertWish(RoomWish wish);

    int insertCustomWish(RoomWish wish);

    int updateWishMemo(@Param("wishId") int wishId, @Param("memo") String memo);

    /** 없으면 null. likedByMe 는 userId 기준 */
    RoomWish findWish(@Param("wishId") int wishId, @Param("userId") String userId);

    /** D8: 카카오 장소 확장 컬럼 포함 단건 조회 */
    RoomWish findWishExtended(@Param("wishId") int wishId, @Param("userId") String userId);

    int countWishes(@Param("roomId") String roomId);

    int deleteWish(@Param("wishId") int wishId);

    /** 이미 눌렀으면 0 (멱등) */
    int insertLike(@Param("wishId") int wishId, @Param("userId") String userId);

    int deleteLike(@Param("wishId") int wishId, @Param("userId") String userId);

    // ---------- 할 일 ----------

    int insertTask(RoomTask task);

    RoomTask findTask(@Param("taskId") int taskId);

    int countTasks(@Param("roomId") String roomId);

    /** title·done 은 null 이면 그대로, 담당자는 setAssignee 가 true 일 때만 (null 이면 비움) 바꾼다 */
    int updateTask(@Param("taskId") int taskId, @Param("title") String title,
            @Param("setAssignee") boolean setAssignee, @Param("assigneeId") String assigneeId,
            @Param("done") Boolean done);

    int deleteTask(@Param("taskId") int taskId);

    // ---------- 공동 방장 권한 요청 ----------

    int insertPermissionRequest(RoomPermissionRequest request);

    RoomPermissionRequest findPendingPermissionRequest(@Param("roomId") String roomId, @Param("userId") String userId);

    RoomPermissionRequest findPermissionRequest(@Param("requestId") long requestId);

    /** 현재 일반 멤버(EDITOR)가 보낸 대기 중인 권한 요청 목록 */
    List<RoomPermissionRequest> listPendingPermissionRequests(@Param("roomId") String roomId);

    int decidePermissionRequest(@Param("requestId") long requestId, @Param("status") String status);

    // ---------- AI 브리핑 보조 ----------

    List<ProposalBrief> listProposalBriefs(@Param("roomId") String roomId);
}
