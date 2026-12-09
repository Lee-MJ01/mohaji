package com.ssafy.bu0305.friend;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.mapper.MemberMapper;
import com.ssafy.bu0305.notification.NotificationService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class FriendServiceImpl implements FriendService {

    static final int MAX_FRIENDS = 200;
    static final int MAX_SENT_PENDING = 50;
    static final int SUGGESTIONS = 10;

    static final String NO_USER = "없는 아이디예요.";
    static final String NO_REQUEST = "받은 친구 요청이 없어요.";
    static final String NO_PENDING = "대기 중인 친구 요청이 없어요.";
    static final String NOT_FRIEND = "친구가 아니에요.";

    private final FriendMapper mapper;
    private final MemberMapper memberMapper;
    private NotificationService notifications;

    @Autowired(required = false)
    void setNotificationService(NotificationService notifications) {
        this.notifications = notifications;
    }

    /**
     * 두 아이디를 DB 와 같은 순서(대소문자 무시)로 정렬한 쌍.
     * 아이디 비교 규칙(utf8mb4_0900_ai_ci)이 대소문자를 구분하지 않아 같은 순서가 나온다.
     */
    static String[] pair(String a, String b) {
        return String.CASE_INSENSITIVE_ORDER.compare(a, b) < 0 ? new String[] { a, b } : new String[] { b, a };
    }

    @Override
    public FriendList list(String userId) {
        List<FriendList.Item> friends = new ArrayList<>();
        List<FriendList.Item> received = new ArrayList<>();
        List<FriendList.Item> sent = new ArrayList<>();
        for (Friendship f : mapper.listFor(userId)) {
            if (f.isAccepted()) {
                friends.add(new FriendList.Item(f.getOtherId(), f.getOtherName(), f.getAcceptedAt()));
            } else if (f.getRequesterId().equalsIgnoreCase(userId)) {
                sent.add(new FriendList.Item(f.getOtherId(), f.getOtherName(), f.getCreatedAt()));
            } else {
                received.add(new FriendList.Item(f.getOtherId(), f.getOtherName(), f.getCreatedAt()));
            }
        }
        return new FriendList(friends, received, sent);
    }

    @Override
    public List<FriendSuggestion> suggestions(String userId) {
        return mapper.suggestions(userId, SUGGESTIONS);
    }

    @Override
    public List<FriendSearchItem> search(String userId, String query) {
        String raw = query == null ? "" : query.trim();
        if (raw.isEmpty()) {
            return List.of();
        }
        String escaped = raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return mapper.searchMembers(userId, escaped, raw, SUGGESTIONS);
    }

    @Override
    @Transactional
    public String request(String userId, String targetId) {
        String target = targetId == null ? "" : targetId.trim();
        if (target.isEmpty()) {
            throw ApiException.badRequest("친구의 아이디를 써 주세요.");
        }
        if (target.equalsIgnoreCase(userId)) {
            throw ApiException.badRequest("내 아이디예요.");
        }
        Member other = memberMapper.selectById(target);
        if (other == null || other.isAdmin()) {
            throw ApiException.notFound(NO_USER);
        }
        String[] p = pair(userId, other.getUserId());
        Friendship row = mapper.findForUpdate(p[0], p[1]);
        if (row != null) {
            if (row.isAccepted()) {
                throw ApiException.conflict("이미 친구예요.");
            }
            if (row.getRequesterId().equalsIgnoreCase(userId)) {
                throw ApiException.conflict("이미 요청을 보냈어요. 상대가 수락하면 친구가 돼요.");
            }
            // 상대가 먼저 보낸 요청이 있으면 서로 원하는 것이니 바로 친구
            requireCapacity(userId);
            mapper.accept(p[0], p[1]);
            notifyFriend(other.getUserId(), "FRIEND_ACCEPTED", "친구가 되었어요",
                    memberName(userId) + "님과 친구가 되었어요.", userId);
            return "ACCEPTED";
        }
        requireCapacity(userId);
        if (mapper.countSentPending(userId) >= MAX_SENT_PENDING) {
            throw ApiException.conflict("수락을 기다리는 요청이 너무 많아요. 보낸 요청을 정리해 주세요.");
        }
        try {
            mapper.insert(p[0], p[1], userId);
        } catch (DuplicateKeyException e) {
            // 두 사람이 동시에 서로에게 보낸 경우 : 다음 요청이 수락으로 처리된다
            throw ApiException.conflict("잠시 후 다시 시도해 주세요.");
        }
        notifyFriend(other.getUserId(), "FRIEND_REQUEST", "새 친구 요청이 왔어요",
                memberName(userId) + "님이 친구 요청을 보냈어요.", userId);
        return "PENDING";
    }

    @Override
    @Transactional
    public void accept(String userId, String requesterId) {
        Friendship row = pendingFrom(userId, requesterId);
        if (row == null || !row.getRequesterId().equalsIgnoreCase(requesterId)) {
            throw ApiException.notFound(NO_REQUEST);
        }
        requireCapacity(userId);
        mapper.accept(row.getUserLo(), row.getUserHi());
        notifyFriend(row.getRequesterId(), "FRIEND_ACCEPTED", "친구 요청이 수락됐어요",
                memberName(userId) + "님이 친구 요청을 수락했어요.", userId);
    }

    @Override
    @Transactional
    public void dismiss(String userId, String otherId) {
        Friendship row = pendingFrom(userId, otherId);
        if (row == null) {
            throw ApiException.notFound(NO_PENDING);
        }
        mapper.delete(row.getUserLo(), row.getUserHi());
    }

    @Override
    @Transactional
    public void unfriend(String userId, String friendId) {
        Friendship row = lock(userId, friendId);
        if (row == null || !row.isAccepted()) {
            throw ApiException.notFound(NOT_FRIEND);
        }
        mapper.delete(row.getUserLo(), row.getUserHi());
    }

    @Override
    public boolean areFriends(String a, String b) {
        if (a == null || b == null || a.equalsIgnoreCase(b)) {
            return false;
        }
        String[] p = pair(a, b);
        Friendship row = mapper.find(p[0], p[1]);
        return row != null && row.isAccepted();
    }

    // ---------- 내부 ----------

    private Friendship lock(String userId, String otherId) {
        if (otherId == null || otherId.isBlank() || otherId.equalsIgnoreCase(userId)) {
            return null;
        }
        String[] p = pair(userId, otherId.trim());
        return mapper.findForUpdate(p[0], p[1]);
    }

    private Friendship pendingFrom(String userId, String otherId) {
        Friendship row = lock(userId, otherId);
        return row == null || row.isAccepted() ? null : row;
    }

    private void requireCapacity(String userId) {
        if (mapper.countAccepted(userId) >= MAX_FRIENDS) {
            throw ApiException.conflict("친구는 " + MAX_FRIENDS + "명까지 둘 수 있어요.");
        }
    }

    private String memberName(String userId) {
        Member m = memberMapper.selectById(userId);
        return m != null && m.getUserName() != null ? m.getUserName() : userId;
    }

    private void notifyFriend(String recipientId, String type, String title, String body, String actorId) {
        if (notifications != null) {
            notifications.notify(recipientId, type, title, body, "/friends", actorId);
        }
    }
}
