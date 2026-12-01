package com.ssafy.bu0305.room;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.room.dto.MessagePage;
import com.ssafy.bu0305.room.dto.RoomMessage;
import com.ssafy.bu0305.room.event.RoomEvent;

/** 방 대화 서비스 (로컬 MySQL 필요, 테스트 후 롤백) */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@Transactional
@RecordApplicationEvents
class RoomChatServiceImplTest {

    @Autowired
    RoomChatService chat;
    @Autowired
    RoomService rooms;
    @Autowired
    TripRoomMapper mapper;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    ApplicationEvents events;

    String roomId;

    @BeforeEach
    void setUp() {
        addMember("rch_owner", "방장");
        addMember("rch_out", "남");
        roomId = rooms.create("rch_owner", "제주 여행").room().getRoomId();
    }

    private void addMember(String id, String name) {
        jdbc.update("INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain) VALUES (?, ?, 'x', ?, 'test.com')",
                id, name, id);
    }

    private ApiException fail(Runnable r) {
        return assertThrows(ApiException.class, r::run);
    }

    @Test
    void send_savesTrimmedAndPublishesChat() {
        RoomMessage saved = chat.send(roomId, "rch_owner", "  안녕하세요  ");
        assertEquals("안녕하세요", saved.getContent());
        assertEquals("USER", saved.getKind());
        assertEquals("rch_owner", saved.getUserId());
        assertEquals("방장", saved.getUserName());

        List<RoomEvent> chats = events.stream(RoomEvent.class).filter(e -> "CHAT".equals(e.type()))
                .collect(Collectors.toList());
        RoomEvent last = chats.get(chats.size() - 1);
        assertEquals(saved.getMessageId(), ((RoomMessage) last.payload()).getMessageId());
        assertEquals("rch_owner", last.actor().userId());
    }

    @Test
    void send_lengthBoundaries() {
        chat.send(roomId, "rch_owner", "가".repeat(500)); // 경계
        ApiException tooLong = fail(() -> chat.send(roomId, "rch_owner", "가".repeat(501)));
        assertEquals(HttpStatus.BAD_REQUEST, tooLong.getStatus());
        assertEquals("대화는 1~500자로 써 주세요.", tooLong.getMessage());
        assertEquals("대화는 1~500자로 써 주세요.", fail(() -> chat.send(roomId, "rch_owner", "   ")).getMessage());
        assertEquals(HttpStatus.BAD_REQUEST, fail(() -> chat.send(roomId, "rch_owner", null)).getStatus());
        // 공백을 지운 뒤 500자면 통과
        chat.send(roomId, "rch_owner", "  " + "가".repeat(500) + "  ");
    }

    @Test
    void send_nonMember_forbidden_sameMessageAsMissingRoom() {
        ApiException notMember = fail(() -> chat.send(roomId, "rch_out", "안녕"));
        ApiException missing = fail(() -> chat.send("00000000-0000-0000-0000-000000000000", "rch_owner", "안녕"));
        assertEquals(HttpStatus.FORBIDDEN, notMember.getStatus());
        assertEquals("들어갈 수 없는 방이에요.", notMember.getMessage());
        assertEquals(notMember.getMessage(), missing.getMessage());
    }

    @Test
    void list_nonMember_forbidden() {
        assertEquals(HttpStatus.FORBIDDEN, fail(() -> chat.list(roomId, "rch_out", null)).getStatus());
    }

    @Test
    void list_paging_120_gives_50_50_20() {
        // 방 만들 때 생기는 시스템 메시지가 있으면 센다: 사용자 대화로 정확히 120개가 되도록 맞춘다
        int existing = mapper.listMessages(roomId, null, 1000).size();
        for (int i = 1; i <= 120 - existing; i++) {
            chat.send(roomId, "rch_owner", "m" + i);
        }
        assertEquals(120, mapper.listMessages(roomId, null, 1000).size());

        MessagePage p1 = chat.list(roomId, "rch_owner", null);
        assertEquals(50, p1.messages().size());
        assertTrue(p1.hasMore());
        // 오래된 → 최신 순
        assertTrue(p1.messages().get(0).getMessageId() < p1.messages().get(49).getMessageId());

        MessagePage p2 = chat.list(roomId, "rch_owner", p1.messages().get(0).getMessageId());
        assertEquals(50, p2.messages().size());
        assertTrue(p2.hasMore());
        assertTrue(p2.messages().get(49).getMessageId() < p1.messages().get(0).getMessageId());

        MessagePage p3 = chat.list(roomId, "rch_owner", p2.messages().get(0).getMessageId());
        assertEquals(20, p3.messages().size());
        assertFalse(p3.hasMore());
    }

    @Test
    void list_exactly50_hasMoreFalse() {
        int existing = mapper.listMessages(roomId, null, 1000).size();
        for (int i = 0; i < 50 - existing; i++) {
            chat.send(roomId, "rch_owner", "m" + i);
        }
        MessagePage p = chat.list(roomId, "rch_owner", null);
        assertEquals(50, p.messages().size());
        assertFalse(p.hasMore());
    }

    @Test
    void system_messageHasNullUser() {
        chat.system(roomId, "테스트가 일어났어요");
        RoomMessage last = mapper.listMessages(roomId, null, 1).get(0);
        assertEquals("SYSTEM", last.getKind());
        assertNull(last.getUserId());
        assertEquals("테스트가 일어났어요", last.getContent());
    }
}
