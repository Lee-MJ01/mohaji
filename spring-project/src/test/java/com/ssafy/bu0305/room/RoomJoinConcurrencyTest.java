package com.ssafy.bu0305.room;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.room.dto.RoomMember;

/** 동시에 입장해도 20명을 넘지 않는다. 실제 커밋이 필요해 트랜잭션 없이 돌리고 직접 정리한다 */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
class RoomJoinConcurrencyTest {

    private static final String PREFIX = "rcj_";

    @Autowired
    RoomService service;
    @Autowired
    TripRoomMapper mapper;
    @Autowired
    JdbcTemplate jdbc;

    private String roomId;

    @AfterEach
    void cleanUp() {
        if (roomId != null) {
            jdbc.update("DELETE FROM trip_rooms WHERE room_id = ?", roomId); // 하위 행은 CASCADE
        }
        jdbc.update("DELETE FROM members WHERE user_id LIKE ?", PREFIX + "%");
    }

    private void addMember(String id) {
        jdbc.update("INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain) VALUES (?, ?, 'x', ?, 'test.com')",
                id, id, id);
    }

    @Test
    void join_concurrent_neverExceeds20() throws Exception {
        addMember(PREFIX + "owner");
        roomId = service.create(PREFIX + "owner", "동시 입장").room().getRoomId();
        for (int i = 1; i < 19; i++) { // 방장 포함 19명
            addMember(PREFIX + i);
            RoomMember m = new RoomMember();
            m.setRoomId(roomId);
            m.setUserId(PREFIX + i);
            m.setRole("EDITOR");
            mapper.insertMember(m);
        }
        assertEquals(19, mapper.countMembers(roomId));
        String token = mapper.findRoom(roomId).getInviteToken();

        int threads = 5;
        for (int i = 0; i < threads; i++) {
            addMember(PREFIX + "j" + i);
        }
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            String userId = PREFIX + "j" + i;
            results.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                try {
                    service.join(token, userId);
                    return true;
                } catch (ApiException e) {
                    assertEquals(HttpStatus.CONFLICT, e.getStatus());
                    assertEquals("방이 꽉 찼어요.", e.getMessage());
                    return false;
                }
            }));
        }
        ready.await();
        go.countDown();
        int success = 0;
        for (Future<Boolean> f : results) {
            if (f.get(30, TimeUnit.SECONDS)) {
                success++;
            }
        }
        pool.shutdown();

        assertEquals(1, success);
        assertEquals(20, mapper.countMembers(roomId));
    }
}
