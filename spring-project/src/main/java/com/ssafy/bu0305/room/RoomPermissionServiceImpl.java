package com.ssafy.bu0305.room;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.notification.NotificationService;
import com.ssafy.bu0305.room.dto.RoomMember;
import com.ssafy.bu0305.room.dto.RoomPermissionRequest;
import com.ssafy.bu0305.room.dto.TripRoom;
import com.ssafy.bu0305.room.event.RoomEvent.Actor;
import com.ssafy.bu0305.room.event.RoomEventPublisher;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class RoomPermissionServiceImpl implements RoomPermissionService {

    static final Duration NUDGE_COOLDOWN = Duration.ofMinutes(30);
    private static final int MAX_NUDGE_ENTRIES = 10_000;

    private final TripRoomMapper mapper;
    private final RoomAccess access;
    private final RoomEventPublisher publisher;
    private final RoomChatService chat;
    private final Clock clock;
    private NotificationService notifications;

    @Autowired(required = false)
    void setNotificationService(NotificationService notifications) {
        this.notifications = notifications;
    }

    /** key = roomId|userId|topic → 만료 시각 */
    private final ConcurrentHashMap<String, Instant> nudgeUntil = new ConcurrentHashMap<>();

    @Override
    public RoomPermissionRequest requestPermission(String roomId, String userId) {
        TripRoom room = access.requireMember(roomId, userId, true);
        RoomMember me = mapper.findMember(roomId, userId);
        if (!"EDITOR".equals(me.getRole())) {
            throw ApiException.badRequest("이미 날짜·예산을 정할 권한이 있어요.");
        }
        if (mapper.findPendingPermissionRequest(roomId, userId) != null) {
            throw ApiException.conflict("이미 요청했어요. 방장의 답을 기다려 주세요.");
        }
        RoomPermissionRequest req = new RoomPermissionRequest();
        req.setRoomId(roomId);
        req.setUserId(userId);
        req.setStatus("PENDING");
        mapper.insertPermissionRequest(req);
        mapper.touchActivity(roomId);

        RoomPermissionRequest saved = mapper.findPermissionRequest(req.getRequestId());
        if (saved == null) {
            req.setUserName(me.getUserName());
            saved = req;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("requestId", saved.getRequestId());
        payload.put("userId", saved.getUserId());
        payload.put("userName", saved.getUserName());
        payload.put("status", saved.getStatus());
        payload.put("createdAt", saved.getCreatedAt());
        publisher.publish("PERMISSION_REQUESTED", roomId, new Actor(me.getUserId(), me.getUserName()), payload);
        chat.system(roomId, "🙋 " + me.getUserName() + "님이 날짜·예산을 정할 권한을 요청했어요.");
        if (notifications != null && room != null) {
            notifications.notify(room.getOwnerId(), "ROOM_PERMISSION_REQUEST", "공동 방장 권한 요청",
                    me.getUserName() + "님이 '" + room.getTitle() + "' 방의 날짜·예산 권한을 요청했어요.",
                    "/rooms/" + roomId, userId);
        }
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public List<RoomPermissionRequest> listPendingRequests(String roomId, String userId) {
        access.requireManager(roomId, userId);
        return mapper.listPendingPermissionRequests(roomId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasPendingRequest(String roomId, String userId) {
        access.requireMember(roomId, userId);
        return mapper.findPendingPermissionRequest(roomId, userId) != null;
    }

    @Override
    public Map<String, Object> approveRequest(String roomId, String userId, long requestId) {
        TripRoom room = access.requireManager(roomId, userId, true);
        RoomPermissionRequest req = requirePendingRequest(roomId, requestId);
        RoomMember target = mapper.findMember(roomId, req.getUserId());
        if (target == null) {
            throw ApiException.notFound("멤버를 찾을 수 없어요.");
        }
        mapper.decidePermissionRequest(requestId, "APPROVED");
        String newRole = "OWNER".equals(target.getRole()) ? "OWNER" : "MANAGER";
        if (!newRole.equals(target.getRole())) {
            mapper.updateRole(roomId, target.getUserId(), newRole);
        }
        mapper.touchActivity(roomId);

        Actor actor = actor(roomId, userId);
        Map<String, Object> rolePayload = new LinkedHashMap<>();
        rolePayload.put("userId", target.getUserId());
        rolePayload.put("userName", target.getUserName());
        rolePayload.put("role", newRole);
        publisher.publish("ROLE_CHANGED", roomId, actor, rolePayload);

        Map<String, Object> decidedPayload = new LinkedHashMap<>();
        decidedPayload.put("requestId", requestId);
        decidedPayload.put("userId", target.getUserId());
        decidedPayload.put("userName", target.getUserName());
        decidedPayload.put("status", "APPROVED");
        publisher.publish("PERMISSION_DECIDED", roomId, actor, decidedPayload);

        chat.system(roomId, "✅ " + target.getUserName() + "님이 공동 방장이 됐어요. 이제 날짜·예산을 정할 수 있어요.");
        if (notifications != null && room != null) {
            notifications.notify(target.getUserId(), "ROOM_PERMISSION_DECIDED", "공동 방장 권한을 받았어요",
                    "'" + room.getTitle() + "' 방에서 날짜·예산을 정할 수 있게 됐어요.",
                    "/rooms/" + roomId, userId);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", "공동 방장 권한을 허락했어요.");
        result.put("userId", target.getUserId());
        result.put("role", newRole);
        return result;
    }

    @Override
    public Map<String, Object> appointManager(String roomId, String userId, String targetUserId) {
        TripRoom room = access.requireManager(roomId, userId, true);
        if (targetUserId == null || targetUserId.isBlank() || targetUserId.equals(userId)
                || targetUserId.equals(room.getOwnerId())) {
            throw ApiException.badRequest("방장이 아닌 다른 멤버를 골라 주세요.");
        }
        RoomMember target = mapper.findMember(roomId, targetUserId);
        if (target == null) {
            throw ApiException.notFound("멤버를 찾을 수 없어요.");
        }
        if ("OWNER".equals(target.getRole())) {
            throw ApiException.badRequest("방장이 아닌 다른 멤버를 골라 주세요.");
        }
        if ("MANAGER".equals(target.getRole())) {
            throw ApiException.conflict("이미 공동 방장이에요.");
        }
        mapper.updateRole(roomId, targetUserId, "MANAGER");
        // 대기 중인 권한 요청이 있으면 함께 승인 처리
        RoomPermissionRequest pending = mapper.findPendingPermissionRequest(roomId, targetUserId);
        Actor actor = actor(roomId, userId);
        if (pending != null) {
            mapper.decidePermissionRequest(pending.getRequestId(), "APPROVED");
            Map<String, Object> decided = new LinkedHashMap<>();
            decided.put("requestId", pending.getRequestId());
            decided.put("userId", target.getUserId());
            decided.put("userName", target.getUserName());
            decided.put("status", "APPROVED");
            publisher.publish("PERMISSION_DECIDED", roomId, actor, decided);
        }
        mapper.touchActivity(roomId);

        Map<String, Object> rolePayload = new LinkedHashMap<>();
        rolePayload.put("userId", target.getUserId());
        rolePayload.put("userName", target.getUserName());
        rolePayload.put("role", "MANAGER");
        publisher.publish("ROLE_CHANGED", roomId, actor, rolePayload);

        chat.system(roomId, "✅ " + target.getUserName() + "님이 공동 방장이 됐어요.");
        if (notifications != null) {
            notifications.notify(target.getUserId(), "ROOM_PERMISSION_DECIDED", "공동 방장이 됐어요",
                    "'" + room.getTitle() + "' 방의 공동 방장으로 지정됐어요. 이제 방장과 같은 일을 할 수 있어요.",
                    "/rooms/" + roomId, userId);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", "공동 방장으로 지정했어요.");
        result.put("userId", target.getUserId());
        result.put("role", "MANAGER");
        return result;
    }

    @Override
    public Map<String, Object> rejectRequest(String roomId, String userId, long requestId) {
        TripRoom room = access.requireManager(roomId, userId, true);
        RoomPermissionRequest req = requirePendingRequest(roomId, requestId);
        mapper.decidePermissionRequest(requestId, "REJECTED");
        mapper.touchActivity(roomId);

        String targetName = req.getUserName();
        if (targetName == null) {
            RoomMember target = mapper.findMember(roomId, req.getUserId());
            targetName = target == null ? "멤버" : target.getUserName();
        }
        Actor actor = actor(roomId, userId);
        Map<String, Object> decidedPayload = new LinkedHashMap<>();
        decidedPayload.put("requestId", requestId);
        decidedPayload.put("userId", req.getUserId());
        decidedPayload.put("userName", targetName);
        decidedPayload.put("status", "REJECTED");
        publisher.publish("PERMISSION_DECIDED", roomId, actor, decidedPayload);

        chat.system(roomId, targetName + "님의 권한 요청을 방장이 정중히 넘겼어요.");
        if (notifications != null && room != null) {
            notifications.notify(req.getUserId(), "ROOM_PERMISSION_DECIDED", "권한 요청 안내",
                    "'" + room.getTitle() + "' 방장이 권한 요청을 정중히 넘겼어요.",
                    "/rooms/" + roomId, userId);
        }
        return Map.of("message", "권한 요청을 넘겼어요.");
    }

    @Override
    public Map<String, Object> revokeManager(String roomId, String userId, String targetUserId) {
        access.requireOwner(roomId, userId, true);
        RoomMember target = targetUserId == null ? null : mapper.findMember(roomId, targetUserId);
        if (target == null) {
            throw ApiException.notFound("멤버를 찾을 수 없어요.");
        }
        if (!"MANAGER".equals(target.getRole())) {
            throw ApiException.badRequest("공동 방장인 멤버만 해제할 수 있어요.");
        }
        mapper.updateRole(roomId, targetUserId, "EDITOR");
        mapper.touchActivity(roomId);

        Actor actor = actor(roomId, userId);
        Map<String, Object> rolePayload = new LinkedHashMap<>();
        rolePayload.put("userId", target.getUserId());
        rolePayload.put("userName", target.getUserName());
        rolePayload.put("role", "EDITOR");
        publisher.publish("ROLE_CHANGED", roomId, actor, rolePayload);

        chat.system(roomId, target.getUserName() + "님의 공동 방장 권한을 해제했어요.");
        return Map.of("message", "공동 방장 권한을 해제했어요.", "userId", target.getUserId(), "role", "EDITOR");
    }

    @Override
    public void nudge(String roomId, String userId, String topic) {
        TripRoom room = access.requireMember(roomId, userId);
        if (userId.equals(room.getOwnerId())) {
            throw ApiException.badRequest("방장은 재촉하기를 누를 수 없어요.");
        }
        String normalized = topic == null ? "" : topic.trim().toUpperCase(Locale.ROOT);
        RoomMember me = mapper.findMember(roomId, userId);
        String name = me == null ? "멤버" : me.getUserName();
        String message = switch (normalized) {
            case "DATES" -> "🔔 " + name + "님이 여행 날짜를 정해 달라고 재촉했어요 ⏰";
            case "BUDGET" -> "🔔 " + name + "님이 1인 예산을 정해 달라고 재촉했어요 💰";
            case "CONFIRM" -> "🔔 " + name + "님이 계획안 확정을 기다리고 있어요 ✅";
            case "TASTE" -> "🔔 " + name + "님이 아직 취향 테스트를 안 한 분들께 부탁했어요 🎮";
            default -> throw ApiException.badRequest("재촉할 항목을 골라 주세요.");
        };

        enforceNudgeCooldown(roomId, userId, normalized);
        mapper.touchActivity(roomId);
        chat.system(roomId, message);
        notifyNudge(room, userId, name, normalized);
    }

    private void notifyNudge(TripRoom room, String senderId, String senderName, String topic) {
        if (notifications == null || room == null) {
            return;
        }
        String roomId = room.getRoomId();
        String roomTitle = room.getTitle() == null ? "여행방" : room.getTitle();
        if ("TASTE".equals(topic)) {
            List<RoomMember> members = mapper.listMembers(roomId);
            if (members == null) return;
            for (RoomMember m : members) {
                notifications.notify(m.getUserId(), "ROOM_NUDGE", "여행 취향 테스트 부탁",
                        "'" + roomTitle + "'에서 " + senderName + "님이 취향 테스트를 부탁했어요.",
                        "/rooms/" + roomId + "?tab=taste", senderId);
            }
            return;
        }
        String tab = switch (topic) {
            case "DATES" -> "dates";
            case "CONFIRM" -> "plans";
            default -> "overview";
        };
        String topicText = switch (topic) {
            case "DATES" -> "여행 날짜를 정해 달라고";
            case "BUDGET" -> "1인 예산을 정해 달라고";
            default -> "계획안 확정을";
        };
        // 방장과 공동 방장 모두에게 알린다 (보낸 사람 제외)
        java.util.Set<String> targets = new java.util.LinkedHashSet<>();
        targets.add(room.getOwnerId());
        List<RoomMember> members = mapper.listMembers(roomId);
        if (members != null) {
            for (RoomMember m : members) {
                if ("MANAGER".equals(m.getRole())) {
                    targets.add(m.getUserId());
                }
            }
        }
        targets.remove(senderId);
        for (String target : targets) {
            notifications.notify(target, "ROOM_NUDGE", "여행방 재촉 알림",
                    "'" + roomTitle + "'에서 " + senderName + "님이 " + topicText + " 재촉했어요.",
                    "/rooms/" + roomId + "?tab=" + tab, senderId);
        }
    }

    private RoomPermissionRequest requirePendingRequest(String roomId, long requestId) {
        RoomPermissionRequest req = mapper.findPermissionRequest(requestId);
        if (req == null || !roomId.equals(req.getRoomId())) {
            throw ApiException.notFound("권한 요청을 찾을 수 없어요.");
        }
        if (!"PENDING".equals(req.getStatus())) {
            throw ApiException.conflict("이미 처리된 요청이에요.");
        }
        return req;
    }

    @Override
    public Map<String, Long> nudgeCooldowns(String roomId, String userId) {
        access.requireMember(roomId, userId);
        Instant now = clock.instant();
        Map<String, Long> out = new LinkedHashMap<>();
        for (String topic : List.of("DATES", "BUDGET", "CONFIRM", "TASTE")) {
            Instant until = nudgeUntil.get(roomId + "|" + userId + "|" + topic);
            if (until != null && until.isAfter(now)) {
                out.put(topic, Math.max(1L, Duration.between(now, until).toSeconds()));
            }
        }
        return out;
    }

    private void enforceNudgeCooldown(String roomId, String userId, String topic) {
        Instant now = clock.instant();
        if (nudgeUntil.size() >= MAX_NUDGE_ENTRIES) {
            nudgeUntil.entrySet().removeIf(e -> !e.getValue().isAfter(now));
        }
        String key = roomId + "|" + userId + "|" + topic;
        Instant until = now.plus(NUDGE_COOLDOWN);
        Instant[] blockedUntil = { null };
        nudgeUntil.compute(key, (k, existing) -> {
            if (existing != null && existing.isAfter(now)) {
                blockedUntil[0] = existing;
                return existing;
            }
            return until;
        });
        if (blockedUntil[0] != null) {
            long remainSec = Math.max(1L, Duration.between(now, blockedUntil[0]).toSeconds());
            long remainMin = (remainSec + 59L) / 60L;
            throw ApiException.tooManyRequests("조금 전에 재촉했어요. 약 " + remainMin + "분 뒤에 다시 눌러 주세요.");
        }
    }

    private Actor actor(String roomId, String userId) {
        RoomMember m = mapper.findMember(roomId, userId);
        return m == null ? null : new Actor(m.getUserId(), m.getUserName());
    }
}
