package com.ssafy.bu0305.friend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.service.MemberService;
import com.ssafy.bu0305.room.RoomService;
import com.ssafy.bu0305.room.dto.RoomMessage;
import com.ssafy.bu0305.room.dto.RoomSnapshot;

/** 친구 요청·수락·끊기 + 여행방에 친구 바로 넣기 (로컬 MySQL 필요, 테스트 후 롤백) */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@Transactional
class FriendServiceImplTest {

    @Autowired
    FriendService service;
    @Autowired
    RoomService rooms;
    @Autowired
    MemberService members;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        addMember("fr_a", "에이");
        addMember("fr_b", "비이");
        addMember("fr_c", "씨이");
        addMember("FR_Z", "제트"); // 대문자 아이디 : 정렬 순서가 DB 와 같아야 한다
        jdbc.update("INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain, role) "
                + "VALUES ('fr_admin', '관리자', 'x', 'fr_admin', 'test.com', 'ADMIN')");
    }

    private void addMember(String id, String name) {
        jdbc.update("INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain) VALUES (?, ?, 'x', ?, 'test.com')",
                id, name, id);
    }

    private HttpStatus statusOf(Runnable r) {
        return assertThrows(ApiException.class, r::run).getStatus();
    }

    private List<String> ids(List<FriendList.Item> items) {
        return items.stream().map(FriendList.Item::userId).toList();
    }

    @Test
    void 요청하면_보낸_쪽과_받은_쪽_목록에_보인다() {
        assertEquals("PENDING", service.request("fr_a", "fr_b"));

        FriendList a = service.list("fr_a");
        assertEquals(List.of("fr_b"), ids(a.sent()));
        assertTrue(a.friends().isEmpty() && a.received().isEmpty());
        assertEquals("비이", a.sent().get(0).userName());

        FriendList b = service.list("fr_b");
        assertEquals(List.of("fr_a"), ids(b.received()));
        assertFalse(service.areFriends("fr_a", "fr_b"));
    }

    @Test
    void 수락하면_서로_친구() {
        service.request("fr_a", "fr_b");
        service.accept("fr_b", "fr_a");

        assertTrue(service.areFriends("fr_a", "fr_b"));
        assertTrue(service.areFriends("fr_b", "fr_a"));
        assertEquals(List.of("fr_b"), ids(service.list("fr_a").friends()));
        assertEquals(List.of("fr_a"), ids(service.list("fr_b").friends()));
        assertTrue(service.list("fr_b").received().isEmpty());
    }

    @Test
    void 보낸_사람은_자기_요청을_수락할_수_없다() {
        service.request("fr_a", "fr_b");
        assertEquals(HttpStatus.NOT_FOUND, statusOf(() -> service.accept("fr_a", "fr_b")));
    }

    @Test
    void 서로_요청하면_바로_친구() {
        service.request("fr_a", "fr_b");
        assertEquals("ACCEPTED", service.request("fr_b", "fr_a"));
        assertTrue(service.areFriends("fr_a", "fr_b"));
    }

    @Test
    void 중복_요청과_이미_친구는_409() {
        service.request("fr_a", "fr_b");
        assertEquals(HttpStatus.CONFLICT, statusOf(() -> service.request("fr_a", "fr_b")));
        service.accept("fr_b", "fr_a");
        assertEquals(HttpStatus.CONFLICT, statusOf(() -> service.request("fr_a", "fr_b")));
        assertEquals(HttpStatus.CONFLICT, statusOf(() -> service.request("fr_b", "fr_a")));
    }

    @Test
    void 나_자신_빈_아이디는_400_없는_사람과_관리자는_404() {
        assertEquals(HttpStatus.BAD_REQUEST, statusOf(() -> service.request("fr_a", "fr_a")));
        assertEquals(HttpStatus.BAD_REQUEST, statusOf(() -> service.request("fr_a", "  ")));
        assertEquals(HttpStatus.NOT_FOUND, statusOf(() -> service.request("fr_a", "fr_nobody")));
        assertEquals(HttpStatus.NOT_FOUND, statusOf(() -> service.request("fr_a", "fr_admin")));
    }

    @Test
    void 대소문자가_섞인_아이디도_한_쌍으로() {
        assertEquals("PENDING", service.request("fr_a", "FR_Z"));
        assertEquals("ACCEPTED", service.request("FR_Z", "fr_a"));
        assertTrue(service.areFriends("fr_a", "FR_Z"));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM friendships WHERE requester_id IN ('fr_a','FR_Z')", Integer.class));
    }

    @Test
    void 거절과_취소는_줄을_지운다() {
        service.request("fr_a", "fr_b");
        service.dismiss("fr_b", "fr_a"); // 거절
        assertTrue(service.list("fr_a").sent().isEmpty());

        service.request("fr_a", "fr_b");
        service.dismiss("fr_a", "fr_b"); // 취소
        assertTrue(service.list("fr_b").received().isEmpty());

        assertEquals(HttpStatus.NOT_FOUND, statusOf(() -> service.dismiss("fr_a", "fr_b")));
    }

    @Test
    void 친구는_거절로_못_지우고_끊기로만() {
        service.request("fr_a", "fr_b");
        service.accept("fr_b", "fr_a");
        assertEquals(HttpStatus.NOT_FOUND, statusOf(() -> service.dismiss("fr_a", "fr_b")));

        service.unfriend("fr_b", "fr_a");
        assertFalse(service.areFriends("fr_a", "fr_b"));
        assertEquals(HttpStatus.NOT_FOUND, statusOf(() -> service.unfriend("fr_a", "fr_b")));
    }

    @Test
    void 보낸_요청이_너무_많으면_409() {
        for (int i = 0; i < FriendServiceImpl.MAX_SENT_PENDING; i++) {
            addMember("fr_p" + i, "대기" + i);
            service.request("fr_a", "fr_p" + i);
        }
        assertEquals(HttpStatus.CONFLICT, statusOf(() -> service.request("fr_a", "fr_b")));
    }

    @Test
    void 회원_탈퇴하면_친구_줄도_사라진다() {
        service.request("fr_a", "fr_b");
        service.accept("fr_b", "fr_a");
        members.withdraw("fr_b");
        assertTrue(service.list("fr_a").friends().isEmpty());
    }

    // ---------- 추천 ----------

    @Test
    void 같은_방_사람을_추천하고_친구_요청한_사람은_뺀다() {
        String roomId = rooms.create("fr_a", "부산").room().getRoomId();
        String token = rooms.snapshot(roomId, "fr_a").inviteToken();
        rooms.join(token, "fr_b");
        rooms.join(token, "fr_c");

        List<String> before = service.suggestions("fr_a").stream().map(FriendSuggestion::getUserId).toList();
        assertEquals(List.of("fr_b", "fr_c"), before.stream().sorted().toList());

        service.request("fr_a", "fr_b");
        List<FriendSuggestion> after = service.suggestions("fr_a");
        assertEquals(List.of("fr_c"), after.stream().map(FriendSuggestion::getUserId).toList());
        assertEquals(1, after.get(0).getRooms());
    }

    // ---------- 여행방에 친구 넣기 ----------

    @Test
    void 친구는_링크_없이_방에_넣을_수_있다() {
        service.request("fr_a", "fr_b");
        service.accept("fr_b", "fr_a");
        String roomId = rooms.create("fr_a", "강릉").room().getRoomId();

        rooms.addFriend(roomId, "fr_a", "fr_b");

        RoomSnapshot snap = rooms.snapshot(roomId, "fr_b"); // 넣어진 사람이 방을 볼 수 있다
        assertEquals(2, snap.members().size());
        List<RoomMessage> msgs = snap.messages();
        assertTrue(msgs.stream().anyMatch(m -> m.getContent().contains("에이님이 비이님을 초대했어요")));
    }

    @Test
    void 친구가_아니면_403_이미_있으면_409_멤버가_아니면_403() {
        String roomId = rooms.create("fr_a", "강릉").room().getRoomId();
        assertEquals(HttpStatus.FORBIDDEN, statusOf(() -> rooms.addFriend(roomId, "fr_a", "fr_c")));

        service.request("fr_a", "fr_b");
        service.accept("fr_b", "fr_a");
        rooms.addFriend(roomId, "fr_a", "fr_b");
        assertEquals(HttpStatus.CONFLICT, statusOf(() -> rooms.addFriend(roomId, "fr_a", "fr_b")));

        // 방 멤버가 아닌 사람은 자기 친구라도 넣을 수 없다
        service.request("fr_c", "FR_Z");
        service.accept("FR_Z", "fr_c");
        assertEquals(HttpStatus.FORBIDDEN, statusOf(() -> rooms.addFriend(roomId, "fr_c", "FR_Z")));
    }

    @Test
    void 이름과_아이디로_친구_후보를_검색하고_관계를_돌려준다() {
        service.request("fr_a", "fr_b");
        List<FriendSearchItem> byName = service.search("fr_a", "비이");
        assertEquals(1, byName.size());
        assertEquals("fr_b", byName.get(0).userId());
        assertEquals("SENT", byName.get(0).relation());

        // 본인·관리자는 검색 결과에서 빠진다
        assertTrue(service.search("fr_a", "에이").stream().noneMatch(r -> r.userId().equals("fr_a")));
        assertTrue(service.search("fr_a", "fr_admin").isEmpty());
        assertTrue(service.search("fr_a", "   ").isEmpty());
    }
}
