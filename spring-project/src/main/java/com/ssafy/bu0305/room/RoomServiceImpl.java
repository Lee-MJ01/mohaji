package com.ssafy.bu0305.room;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.friend.FriendService;
import com.ssafy.bu0305.notification.NotificationService;
import com.ssafy.bu0305.room.dto.JoinPreview;
import com.ssafy.bu0305.room.dto.MemberInfo;
import com.ssafy.bu0305.room.dto.RoomAvailability;
import com.ssafy.bu0305.room.dto.RoomMember;
import com.ssafy.bu0305.room.dto.RoomMessage;
import com.ssafy.bu0305.room.dto.RoomSnapshot;
import com.ssafy.bu0305.room.dto.RoomSummary;
import com.ssafy.bu0305.room.dto.TripRoom;
import com.ssafy.bu0305.room.event.RoomEvent.Actor;
import com.ssafy.bu0305.room.event.RoomEventPublisher;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RoomServiceImpl implements RoomService {

    static final int MAX_MEMBERS = 20;
    static final int MAX_OWNED_ROOMS = 20;
    static final int MAX_TITLE = 40;
    static final int SNAPSHOT_MESSAGES = 50;

    private static final String BAD_TOKEN = "초대 링크가 바뀌었거나 없는 방이에요.";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final TripRoomMapper mapper;
    private final RoomAccess access;
    private final RoomEventPublisher publisher;
    private final RoomChatService chat;
    private final RoomPresence presence;
    private final FriendService friends;
    private final ReceiptFiles receiptFiles;
    private NotificationService notifications;
    /** 27_wishes_and_bookmarks.sql 적용 감지 */
    private volatile boolean customWishReady = false;

    @Autowired(required = false)
    void setNotificationService(NotificationService notifications) {
        this.notifications = notifications;
    }

    // ======================= 방 =======================

    @Override
    @Transactional
    public RoomSnapshot create(String userId, String title) {
        String clean = cleanTitle(title);
        if (mapper.countOwnedRooms(userId) >= MAX_OWNED_ROOMS) {
            throw ApiException.conflict("방은 20개까지 만들 수 있어요.");
        }
        TripRoom room = new TripRoom();
        room.setRoomId(java.util.UUID.randomUUID().toString());
        room.setOwnerId(userId);
        room.setTitle(clean);
        room.setInviteToken(newToken());
        mapper.insertRoom(room);

        RoomMember owner = new RoomMember();
        owner.setRoomId(room.getRoomId());
        owner.setUserId(userId);
        owner.setRole("OWNER");
        mapper.insertMember(owner);
        mapper.touchActivity(room.getRoomId());
        return buildSnapshot(room.getRoomId(), userId);
    }

    @Override
    public List<RoomSummary> myRooms(String userId) {
        return mapper.listMyRooms(userId);
    }

    @Override
    @Transactional
    public RoomSnapshot snapshot(String roomId, String userId) {
        access.requireMember(roomId, userId);
        RoomSnapshot snap = buildSnapshot(roomId, userId);
        mapper.touchLastSeen(roomId, userId);
        return snap;
    }

    @Override
    @Transactional
    public void rename(String roomId, String userId, String title) {
        String clean = cleanTitle(title);
        access.requireManager(roomId, userId, true);
        TripRoom change = new TripRoom();
        change.setRoomId(roomId);
        change.setTitle(clean);
        mapper.updateRoom(change, false, false, false);
        mapper.touchActivity(roomId);
        publisher.publish("ROOM_UPDATED", roomId, actor(roomId, userId), Map.of("title", clean));
        chat.system(roomId, "방 이름이 '" + clean + "'(으)로 바뀌었어요");
    }

    @Override
    @Transactional
    public void delete(String roomId, String userId) {
        access.requireOwner(roomId, userId, true);
        Actor actor = actor(roomId, userId);
        deleteRoomAndPlans(roomId);
        publisher.publish("ROOM_DELETED", roomId, actor, Map.of());
    }

    @Override
    @Transactional
    public String resetInviteToken(String roomId, String userId) {
        access.requireManager(roomId, userId, true);
        mapper.touchActivity(roomId);
        return rotateInviteToken(roomId, actor(roomId, userId));
    }

    private String rotateInviteToken(String roomId, Actor actor) {
        String token = newToken();
        mapper.updateInviteToken(roomId, token);
        publisher.publish("INVITE_RESET", roomId, actor, Map.of("inviteToken", token));
        return token;
    }

    // ======================= 초대·입장 =======================

    @Override
    public JoinPreview preview(String token, String userId) {
        TripRoom room = token == null ? null : mapper.findRoomByToken(token);
        if (room == null) {
            throw ApiException.forbidden(BAD_TOKEN);
        }
        String roomId = room.getRoomId();
        RoomMember owner = mapper.findMember(roomId, room.getOwnerId());
        int count = mapper.countMembers(roomId);
        boolean already = userId != null && mapper.findMember(roomId, userId) != null;
        return new JoinPreview(room.getTitle(), owner == null ? null : owner.getUserName(), count,
                count >= MAX_MEMBERS, already, already ? roomId : null);
    }

    @Override
    @Transactional
    public String join(String token, String userId) {
        // 토큰으로 방 행을 잠그며 찾는다: 동시에 들어와도 한 번에 한 명씩 인원을 센다
        TripRoom room = token == null ? null : mapper.findRoomByTokenForUpdate(token);
        if (room == null) {
            throw ApiException.forbidden(BAD_TOKEN);
        }
        String roomId = room.getRoomId();
        if (mapper.findMember(roomId, userId) != null) {
            return roomId;
        }
        if (mapper.countMembers(roomId) >= MAX_MEMBERS) {
            throw ApiException.conflict("방이 꽉 찼어요.");
        }
        RoomMember saved = insertEditor(roomId, userId);
        if (saved == null) {
            return roomId; // 같은 사람이 동시에 두 번 누른 경우
        }
        publisher.publish("MEMBER_JOINED", roomId, actorOf(saved), MemberInfo.of(saved, false));
        chat.system(roomId, saved.getUserName() + "님이 들어왔어요");
        return roomId;
    }

    // ======================= 나가기·내보내기·방장 =======================

    @Override
    @Transactional
    public MemberInfo addFriend(String roomId, String userId, String friendId) {
        TripRoom room = access.requireMember(roomId, userId, true); // 방 행을 잠가 인원을 한 번에 한 명씩 센다
        String target = friendId == null ? "" : friendId.trim();
        if (!friends.areFriends(userId, target)) {
            throw ApiException.forbidden("친구만 바로 넣을 수 있어요. 다른 사람은 초대 링크를 보내 주세요.");
        }
        if (mapper.findMember(room.getRoomId(), target) != null) {
            throw ApiException.conflict("이미 이 방에 있어요.");
        }
        if (mapper.countMembers(roomId) >= MAX_MEMBERS) {
            throw ApiException.conflict("방이 꽉 찼어요.");
        }
        RoomMember saved = insertEditor(roomId, target);
        if (saved == null) {
            throw ApiException.conflict("이미 이 방에 있어요.");
        }
        Actor inviter = actor(roomId, userId);
        MemberInfo info = MemberInfo.of(saved, false);
        publisher.publish("MEMBER_JOINED", roomId, inviter, info);
        chat.system(roomId, inviter.name() + "님이 " + saved.getUserName() + "님을 초대했어요");
        if (notifications != null) {
            notifications.notify(target, "ROOM_INVITE", "여행방에 초대됐어요",
                    inviter.name() + "님이 '" + room.getTitle() + "' 여행방에 초대했어요.",
                    "/rooms/" + roomId, userId);
        }
        return info;
    }

    @Override
    @Transactional
    public void removeMember(String roomId, String requesterId, String targetId) {
        TripRoom room = access.requireMember(roomId, requesterId, true);
        boolean self = requesterId.equals(targetId);

        if (self) {
            if (requesterId.equals(room.getOwnerId())) {
                if (mapper.countMembers(roomId) > 1) {
                    throw ApiException.badRequest("방장은 방장을 넘긴 뒤 나갈 수 있어요.");
                }
                Actor actor = actor(roomId, requesterId);
                deleteLastMemberRoom(roomId, requesterId, actor);
                return;
            }
            leave(room, requesterId, "MEMBER_LEFT", "님이 나갔어요", requesterId);
            return;
        }

        // 일반 멤버는 방장·공동 방장이 내보낼 수 있고, 방장·공동 방장을 내보내는 건 방장만 할 수 있다
        access.requireManager(roomId, requesterId, true);
        RoomMember targetMember = mapper.findMember(roomId, targetId);
        if (targetMember == null) {
            throw ApiException.notFound("멤버를 찾을 수 없어요.");
        }
        boolean targetIsStaff = targetId.equals(room.getOwnerId()) || "OWNER".equals(targetMember.getRole())
                || "MANAGER".equals(targetMember.getRole());
        if (targetIsStaff && !requesterId.equals(room.getOwnerId())) {
            throw ApiException.forbidden(RoomAccess.OWNER_ONLY);
        }
        leave(room, targetId, "MEMBER_KICKED", "님을 내보냈어요", requesterId);
    }

    @Override
    @Transactional
    public void transferOwner(String roomId, String userId, String newOwnerId) {
        TripRoom room = access.requireOwner(roomId, userId, true);
        if (newOwnerId == null || newOwnerId.equals(userId)) {
            throw ApiException.badRequest("다른 멤버를 골라 주세요.");
        }
        RoomMember target = mapper.findMember(roomId, newOwnerId);
        if (target == null) {
            throw ApiException.badRequest("방 멤버만 방장이 될 수 있어요.");
        }
        Actor actor = actor(roomId, userId);
        changeOwner(room, target);
        mapper.touchActivity(roomId);
        publisher.publish("OWNER_CHANGED", roomId, actor, Map.of("ownerId", newOwnerId));
        chat.system(roomId, "방장이 " + target.getUserName() + "님으로 바뀌었어요");
    }

    @Override
    @Transactional
    public void handleWithdraw(String userId) {
        Set<String> roomIds = new LinkedHashSet<>(mapper.listRoomIdsOwnedBy(userId));
        for (RoomSummary s : mapper.listMyRooms(userId)) {
            roomIds.add(s.getRoomId());
        }
        for (String roomId : roomIds) {
            TripRoom room = mapper.findRoomForUpdate(roomId);
            if (room == null) {
                continue;
            }
            RoomMember me = mapper.findMember(roomId, userId);
            if (userId.equals(room.getOwnerId())) {
                RoomMember next = mapper.findEarliestOtherMember(roomId, userId);
                if (next == null) {
                    deleteLastMemberRoom(roomId, userId, actorOf(me));
                    continue;
                }
                changeOwner(room, next);
                publisher.publish("OWNER_CHANGED", roomId, actorOf(me), Map.of("ownerId", next.getUserId()));
                chat.system(roomId, "방장이 " + next.getUserName() + "님으로 바뀌었어요");
            }
            if (me != null) {
                leave(room, userId, "MEMBER_LEFT", "님이 나갔어요", userId);
            }
        }
    }

    // ======================= 내부 =======================

    /** 편집자로 넣고 저장된 멤버를 돌려준다 (이미 있으면 null) */
    private RoomMember insertEditor(String roomId, String userId) {
        RoomMember member = new RoomMember();
        member.setRoomId(roomId);
        member.setUserId(userId);
        member.setRole("EDITOR");
        try {
            mapper.insertMember(member);
        } catch (DuplicateKeyException e) {
            return null;
        }
        mapper.touchActivity(roomId);
        return mapper.findMember(roomId, userId);
    }

    /** 멤버 한 명을 방에서 뺀다: 가능한 날·👍 삭제, 담당자 비우기, 찜·할 일·대화는 남김 */
    private void leave(TripRoom room, String targetId, String eventType, String messageSuffix, String actorId) {
        String roomId = room.getRoomId();
        RoomMember target = mapper.findMember(roomId, targetId);
        RoomMember actorMember = mapper.findMember(roomId, actorId);
        mapper.deleteAvailabilityByUser(roomId, targetId);
        mapper.deleteLikesByUser(roomId, targetId);
        mapper.clearTaskAssignee(roomId, targetId);
        mapper.deleteMember(roomId, targetId);
        mapper.touchActivity(roomId);
        Actor actor = actorOf(actorMember);
        publisher.publish(eventType, roomId, actor, Map.of("userId", targetId));
        if ("MEMBER_KICKED".equals(eventType)) {
            rotateInviteToken(roomId, actor);
        }
        chat.system(roomId, target.getUserName() + messageSuffix);
    }

    /** 마지막 멤버가 나가면 소켓을 닫는 퇴장 이벤트를 방 삭제 이벤트보다 먼저 발행한다 */
    private void deleteLastMemberRoom(String roomId, String userId, Actor actor) {
        deleteRoomAndPlans(roomId);
        publisher.publish("MEMBER_LEFT", roomId, actor, Map.of("userId", userId));
        publisher.publish("ROOM_DELETED", roomId, actor, Map.of());
    }

    private void deleteRoomAndPlans(String roomId) {
        receiptFiles.deleteRoomAfterCommit(roomId);
        mapper.deleteProposalPlans(roomId);
        mapper.deleteRoom(roomId);
    }

    private void changeOwner(TripRoom room, RoomMember newOwner) {
        mapper.transferProposalPlans(room.getRoomId(), newOwner.getUserId());
        mapper.updateOwner(room.getRoomId(), newOwner.getUserId());
        mapper.updateRole(room.getRoomId(), room.getOwnerId(), "EDITOR");
        mapper.updateRole(room.getRoomId(), newOwner.getUserId(), "OWNER");
    }

    private RoomSnapshot buildSnapshot(String roomId, String userId) {
        TripRoom room = mapper.findRoom(roomId);
        Set<String> online = presence.onlineUserIds(roomId);
        List<MemberInfo> members = new ArrayList<>();
        String myRole = null;
        for (RoomMember m : mapper.listMembers(roomId)) {
            members.add(MemberInfo.of(m, online.contains(m.getUserId())));
            if (m.getUserId().equals(userId)) {
                myRole = m.getRole();
            }
        }
        Map<String, List<LocalDate>> availability = new LinkedHashMap<>();
        for (RoomAvailability a : mapper.listAvailability(roomId)) {
            availability.computeIfAbsent(a.getUserId(), k -> new ArrayList<>()).add(a.getDay());
        }
        // 최신 50개(+1로 더 있는지 확인)를 오래된 → 최신 순으로
        List<RoomMessage> recent = new ArrayList<>(mapper.listMessages(roomId, null, SNAPSHOT_MESSAGES + 1));
        boolean hasMore = recent.size() > SNAPSHOT_MESSAGES;
        if (hasMore) {
            recent = recent.subList(0, SNAPSHOT_MESSAGES);
        }
        recent = new ArrayList<>(recent);
        Collections.reverse(recent);

        return new RoomSnapshot(room, new RoomSnapshot.Me(userId, myRole), room.getInviteToken(), members,
                availability, listWishesSmart(roomId, userId), mapper.listTasks(roomId), recent, hasMore,
                presence.viewing(roomId));
    }

    private List<com.ssafy.bu0305.room.dto.RoomWish> listWishesSmart(String roomId, String userId) {
        if (!customWishReady && mapper.countCustomWishColumn() > 0) {
            customWishReady = true;
        }
        return customWishReady ? mapper.listWishesExtended(roomId, userId) : mapper.listWishes(roomId, userId);
    }

    private Actor actor(String roomId, String userId) {
        return actorOf(mapper.findMember(roomId, userId));
    }

    private Actor actorOf(RoomMember m) {
        return m == null ? null : new Actor(m.getUserId(), m.getUserName());
    }

    private String cleanTitle(String title) {
        String clean = title == null ? "" : title.trim();
        if (clean.isEmpty() || clean.length() > MAX_TITLE) {
            throw ApiException.badRequest("방 이름은 1~40자로 써 주세요.");
        }
        return clean;
    }

    /** 32바이트 난수 → base64url(패딩 없음) 43자. 로그·오류 메시지에 쓰지 않는다 */
    private String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
