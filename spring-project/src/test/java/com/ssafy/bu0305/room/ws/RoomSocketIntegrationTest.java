package com.ssafy.bu0305.room.ws;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Type;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.converter.StringMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import com.ssafy.bu0305.room.RoomService;
import com.ssafy.bu0305.room.TripRoomMapper;
import com.ssafy.bu0305.util.PasswordUtil;

/**
 * 실제 서버를 띄워 실시간 연결을 끝까지 확인한다 (로컬 MySQL 필요).
 * 실제로 커밋되므로 만든 행은 테스트 뒤에 직접 지운다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "enjoytrip.news.auto-crawl=false")
class RoomSocketIntegrationTest {

    private static final String PREFIX = "rsi_";
    private static final String PW = "pw1234!!";
    private static final long WAIT_SEC = 5;

    @LocalServerPort
    int port;
    @Autowired
    RoomService service;
    @Autowired
    TripRoomMapper mapper;
    @Autowired
    RoomSocketRegistry registry;
    @Autowired
    JdbcTemplate jdbc;

    private final HttpClient http = HttpClient.newHttpClient();
    private final List<WebSocketStompClient> clients = new ArrayList<>();
    private String roomId;

    /** 연결 하나를 지켜보는 핸들러: 받은 소식, ERROR 프레임, 연결 끊김을 모은다 */
    private static class Probe extends StompSessionHandlerAdapter {
        final List<String> seen = new java.util.concurrent.CopyOnWriteArrayList<>();
        final BlockingQueue<String> messages = new LinkedBlockingQueue<>();
        final CompletableFuture<Void> errorOrClosed = new CompletableFuture<>();
        final CompletableFuture<Void> errorFrame = new CompletableFuture<>();

        @Override
        public Type getPayloadType(StompHeaders headers) {
            return String.class;
        }

        @Override
        public void handleFrame(StompHeaders headers, Object payload) {
            if (headers.getDestination() == null) { // 목적지가 없는 프레임 = ERROR
                errorFrame.complete(null);
                errorOrClosed.complete(null);
            }
        }

        @Override
        public void handleTransportError(StompSession session, Throwable exception) {
            errorOrClosed.complete(null);
        }

        @Override
        public void handleException(StompSession session, org.springframework.messaging.simp.stomp.StompCommand command,
                StompHeaders headers, byte[] payload, Throwable exception) {
            errorOrClosed.complete(null);
        }
    }

    @BeforeEach
    void setUp() {
        addMember(PREFIX + "a", "에이");
        addMember(PREFIX + "b", "비이");
        addMember(PREFIX + "c", "씨이");
        roomId = service.create(PREFIX + "b", "실시간 방").room().getRoomId(); // b 가 방장
        service.join(mapper.findRoom(roomId).getInviteToken(), PREFIX + "a");
    }

    @AfterEach
    void cleanUp() {
        clients.forEach(WebSocketStompClient::stop);
        jdbc.update("DELETE FROM trip_rooms WHERE room_id = ?", roomId); // 하위 행은 CASCADE
        jdbc.update("DELETE FROM members WHERE user_id LIKE ?", PREFIX + "%");
    }

    private void addMember(String id, String name) {
        jdbc.update(
                "INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain) VALUES (?, ?, ?, ?, 'test.com')",
                id, name, PasswordUtil.hash(PW), id);
    }

    // ---------- 도우미 ----------

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    private HttpResponse<String> send(HttpRequest.Builder b) throws Exception {
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** 로그인해서 JSESSIONID 쿠키 값을 돌려준다 */
    private String login(String userId) throws Exception {
        HttpResponse<String> res = send(HttpRequest.newBuilder(URI.create(url("/api/auth/login")))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"userId\":\"" + userId + "\",\"userPw\":\"" + PW + "\"}")));
        assertEquals(200, res.statusCode());
        return res.headers().allValues("set-cookie").stream().filter(c -> c.startsWith("JSESSIONID="))
                .map(c -> c.substring(0, c.indexOf(';'))).findFirst().orElseThrow();
    }

    private HttpResponse<String> call(String method, String path, String cookie, String body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url(path))).header("Cookie", cookie)
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return send(b);
    }

    private WebSocketStompClient newClient() {
        WebSocketStompClient c = new WebSocketStompClient(new StandardWebSocketClient());
        // 서버 소식은 application/json 으로 오므로 문자열 그대로 받도록 허용
        c.setMessageConverter(new StringMessageConverter() {
            {
                addSupportedMimeTypes(new org.springframework.util.MimeType("application", "json"));
            }
        });
        c.start();
        clients.add(c);
        return c;
    }

    private StompSession connect(String cookie, Probe probe) throws Exception {
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        if (cookie != null) {
            headers.add("Cookie", cookie);
        }
        return newClient().connectAsync("ws://localhost:" + port + "/ws", headers, new StompHeaders(), probe)
                .get(WAIT_SEC, TimeUnit.SECONDS);
    }

    /** 방을 구독하고 레지스트리에 반영될 때까지 기다린다 */
    private void subscribeRoom(StompSession s, Probe probe, String room, String userId) throws Exception {
        s.subscribe("/topic/rooms/" + room, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return String.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                probe.messages.add((String) payload);
            }
        });
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SEC);
        while (!registry.onlineUserIds(room).contains(userId)) {
            assertTrue(System.nanoTime() < deadline, "구독이 반영되지 않았어요");
            Thread.sleep(20);
        }
    }

    /** 조건에 맞는 소식이 올 때까지 기다린다 (없으면 null) */
    private String await(Probe probe, Predicate<String> match) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SEC);
        while (true) {
            long left = deadline - System.nanoTime();
            if (left <= 0) {
                return null;
            }
            String m = probe.messages.poll(left, TimeUnit.NANOSECONDS);
            if (m == null) {
                return null;
            }
            probe.seen.add(m);
            if (match.test(m)) {
                return m;
            }
        }
    }

    // ---------- 시나리오 ----------

    @Test
    void connect_withoutLogin_fails() {
        assertThrows(ExecutionException.class, () -> connect(null, new Probe()));
        assertThrows(ExecutionException.class, () -> connect("JSESSIONID=not-a-session", new Probe()));
    }

    @Test
    void member_receivesRoomUpdated_whenOwnerRenamesViaRest() throws Exception {
        String cookieA = login(PREFIX + "a");
        String cookieB = login(PREFIX + "b");
        Probe pa = new Probe();
        StompSession sa = connect(cookieA, pa);
        subscribeRoom(sa, pa, roomId, PREFIX + "a");

        HttpResponse<String> res = call("PATCH", "/api/rooms/" + roomId, cookieB, "{\"title\":\"새 이름\"}");
        assertEquals(200, res.statusCode());

        String event = await(pa, m -> m.contains("\"type\":\"ROOM_UPDATED\""));
        assertNotNull(event, "ROOM_UPDATED 를 받지 못했어요: " + pa.seen);
        assertTrue(event.contains("새 이름"));
    }

    @Test
    void nonMember_subscribeIsRejected() throws Exception {
        String cookieC = login(PREFIX + "c");
        Probe pc = new Probe();
        StompSession sc = connect(cookieC, pc);
        sc.subscribe("/topic/rooms/" + roomId, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return String.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                pc.messages.add((String) payload);
            }
        });
        pc.errorOrClosed.get(WAIT_SEC, TimeUnit.SECONDS); // ERROR 프레임 또는 연결 종료
        assertTrue(registry.onlineUserIds(roomId).isEmpty());
    }

    @Test
    void presence_listsOnlineMembers_andSnapshotShowsThem() throws Exception {
        String cookieA = login(PREFIX + "a");
        String cookieB = login(PREFIX + "b");
        Probe pa = new Probe();
        Probe pb = new Probe();
        StompSession sa = connect(cookieA, pa);
        subscribeRoom(sa, pa, roomId, PREFIX + "a");
        StompSession sb = connect(cookieB, pb);
        subscribeRoom(sb, pb, roomId, PREFIX + "b");

        // a 는 b 가 들어온 것을 알게 된다
        String presence = await(pa, m -> m.contains("\"type\":\"PRESENCE\"") && m.contains(PREFIX + "b"));
        assertNotNull(presence, "접속 중 표시를 받지 못했어요");

        var snap = service.snapshot(roomId, PREFIX + "a");
        assertTrue(snap.members().stream().filter(m -> m.userId().equals(PREFIX + "b")).findFirst().orElseThrow().online());

        // 연결을 끊으면 접속 중에서 빠진다
        sb.disconnect();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SEC);
        while (registry.onlineUserIds(roomId).contains(PREFIX + "b")) {
            assertTrue(System.nanoTime() < deadline, "끊긴 연결이 남아 있어요");
            Thread.sleep(20);
        }
    }

    @Test
    void kickedMember_connectionClosed_andCannotResubscribe() throws Exception {
        String cookieA = login(PREFIX + "a");
        String cookieB = login(PREFIX + "b");
        Probe pa = new Probe();
        StompSession sa = connect(cookieA, pa);
        subscribeRoom(sa, pa, roomId, PREFIX + "a");

        HttpResponse<String> res = call("DELETE", "/api/rooms/" + roomId + "/members/" + PREFIX + "a", cookieB, null);
        assertEquals(200, res.statusCode());
        pa.errorOrClosed.get(WAIT_SEC, TimeUnit.SECONDS);

        // 다시 붙어도 그 방은 구독할 수 없다
        Probe again = new Probe();
        StompSession sa2 = connect(cookieA, again);
        sa2.subscribe("/topic/rooms/" + roomId, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return String.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                again.messages.add((String) payload);
            }
        });
        again.errorOrClosed.get(WAIT_SEC, TimeUnit.SECONDS);
        assertTrue(registry.onlineUserIds(roomId).isEmpty());
    }

    @Test
    void logout_closesConnection() throws Exception {
        String cookieA = login(PREFIX + "a");
        Probe pa = new Probe();
        StompSession sa = connect(cookieA, pa);
        subscribeRoom(sa, pa, roomId, PREFIX + "a");

        HttpResponse<String> res = call("POST", "/api/auth/logout", cookieA, null);
        assertEquals(200, res.statusCode());
        pa.errorOrClosed.get(WAIT_SEC, TimeUnit.SECONDS);

        // 로그아웃한 세션으로는 다시 붙을 수 없다
        assertThrows(ExecutionException.class, () -> connect(cookieA, new Probe()));
    }
}
