package com.ssafy.bu0305.room;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.room.dto.MessagePage;
import com.ssafy.bu0305.room.dto.RoomMember;
import com.ssafy.bu0305.room.dto.RoomMessage;
import com.ssafy.bu0305.room.event.RoomEvent.Actor;
import com.ssafy.bu0305.room.event.RoomEventPublisher;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class RoomChatServiceImpl implements RoomChatService {

    static final int PAGE_SIZE = 50;
    static final int MAX_CONTENT = 500;

    private final TripRoomMapper mapper;
    private final RoomAccess access;
    private final RoomEventPublisher publisher;

    @Override
    @Transactional(readOnly = true)
    public MessagePage list(String roomId, String userId, Long before) {
        access.requireMember(roomId, userId);
        // 하나 더 읽어 더 오래된 대화가 남았는지 확인한다 (최신 먼저 → 오래된 → 최신 순으로 뒤집기)
        List<RoomMessage> found = new ArrayList<>(mapper.listMessages(roomId, before, PAGE_SIZE + 1));
        boolean hasMore = found.size() > PAGE_SIZE;
        List<RoomMessage> page = new ArrayList<>(hasMore ? found.subList(0, PAGE_SIZE) : found);
        Collections.reverse(page);
        return new MessagePage(page, hasMore);
    }

    @Override
    @Transactional
    public RoomMessage send(String roomId, String userId, String content) {
        access.requireMember(roomId, userId); // 확정된 방에서도 대화는 할 수 있다
        String clean = content == null ? "" : content.trim();
        if (clean.isEmpty() || clean.length() > MAX_CONTENT) {
            throw ApiException.badRequest("대화는 1~500자로 써 주세요.");
        }
        RoomMessage msg = new RoomMessage();
        msg.setRoomId(roomId);
        msg.setUserId(userId);
        msg.setKind("USER");
        msg.setContent(clean);
        mapper.insertMessage(msg);
        mapper.touchActivity(roomId);
        RoomMessage saved = mapper.findMessage(msg.getMessageId());
        RoomMember me = mapper.findMember(roomId, userId);
        publisher.publish("CHAT", roomId, new Actor(me.getUserId(), me.getUserName()), saved);
        return saved;
    }

    @Override
    @Transactional
    public void system(String roomId, String text) {
        RoomMessage msg = new RoomMessage();
        msg.setRoomId(roomId);
        msg.setKind("SYSTEM");
        msg.setContent(text);
        mapper.insertMessage(msg);
        publisher.publish("CHAT", roomId, null, mapper.findMessage(msg.getMessageId()));
    }
}
