package com.ssafy.bu0305.taste;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.room.RoomBoardService;
import com.ssafy.bu0305.room.RoomService;

/** 여행방 취향 합의·추천 (로컬 MySQL·관광지 데이터 필요, 테스트 후 롤백) */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@Transactional
class RoomTasteServiceTest {

    @Autowired
    RoomTasteService service;
    @Autowired
    TasteService tastes;
    @Autowired
    RoomService rooms;
    @Autowired
    RoomBoardService board;
    @Autowired
    JdbcTemplate jdbc;

    String roomId;

    @BeforeEach
    void setUp() {
        for (String id : new String[] { "rt_a", "rt_b", "rt_c", "rt_out" }) {
            jdbc.update("INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain) VALUES (?, ?, 'x', ?, 'test.com')",
                    id, id, id);
        }
        roomId = rooms.create("rt_a", "취향 방").room().getRoomId();
        String token = rooms.snapshot(roomId, "rt_a").inviteToken();
        rooms.join(token, "rt_b");
        rooms.join(token, "rt_c");
        // a : 모두 오른쪽(빡빡·액티브·자연·먹방·역사·플렉스), b : 액티브만 반대, c : 아직 안 함
        tastes.save("rt_a", rightAll());
        tastes.save("rt_b", rightAllExceptActive());
    }

    private static String rightAll() {
        StringBuilder sb = new StringBuilder();
        TasteQuestions.ALL.forEach(q -> sb.append(q.aRight() ? 'A' : 'B'));
        return sb.toString();
    }

    private static String rightAllExceptActive() {
        StringBuilder sb = new StringBuilder();
        TasteQuestions.ALL.forEach(q -> {
            boolean right = q.axis() != TasteAxis.ACTIVE;
            sb.append(right == q.aRight() ? 'A' : 'B');
        });
        return sb.toString();
    }

    @Test
    void 멤버별로_했는지와_합친_결과() {
        RoomTasteService.Summary s = service.summary(roomId, "rt_c");
        assertEquals(3, s.members().size());
        assertEquals(2, s.group().count());
        assertFalse(s.members().stream().filter(m -> m.userId().equals("rt_c")).findFirst().orElseThrow().done());
        assertEquals(100, s.groupScores().get("nature"));
        assertEquals(0, s.groupScores().get("active"));
        assertEquals("SPLIT", s.group().axes().stream().filter(a -> a.key().equals("active")).findFirst().orElseThrow().state());
        assertEquals(1, s.group().tips().size());
        assertNull(s.defaultSido()); // 찜이 없으면 기본 지역 없음
    }

    @Test
    void 멤버가_아니면_403() {
        ApiException e = assertThrows(ApiException.class, () -> service.summary(roomId, "rt_out"));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
    }

    @Test
    void 지역이_없으면_400_찜이_있으면_그_지역으로_추천() {
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> service.recommend(roomId, "rt_a", null, null)).getStatus());

        Integer jeju = jdbc.queryForObject("SELECT no FROM attractions WHERE area_code = 39 AND title LIKE '성산일출봉%' LIMIT 1", Integer.class);
        board.addWish(roomId, "rt_a", jeju, null);
        RoomTasteService.Recommendations r = service.recommend(roomId, "rt_a", null, null);
        assertEquals(39, r.sidoCode());
        assertEquals(RoomTasteService.RECOMMEND, r.items().size());
        assertTrue(r.items().stream().noneMatch(p -> p.no() == jeju), "이미 찜한 곳은 빼고");
        // 자연·먹방·역사 취향 : 1등은 이유가 붙고, 점수는 내림차순
        assertFalse(r.items().get(0).reasons().isEmpty());
        for (int i = 1; i < r.items().size(); i++) {
            assertTrue(r.items().get(i - 1).score() >= r.items().get(i).score());
        }
        // 먹방 취향(둘 다 +100)이면 음식점 4곳까지
        assertTrue(r.items().stream().filter(p -> p.contentTypeId() == 39).count() <= RoomTasteService.restaurantQuota(100));
        assertEquals(1, RoomTasteService.restaurantQuota(-100));
        // 한 유형이 PER_TYPE 개를 넘지 않는다
        r.items().stream().collect(java.util.stream.Collectors.groupingBy(RoomTasteService.Pick::contentTypeId))
                .values().forEach(list -> assertTrue(list.size() <= RoomTasteService.PER_TYPE));
    }

    @Test
    void 지역을_직접_고르면_그_지역() {
        RoomTasteService.Recommendations r = service.recommend(roomId, "rt_b", 1, null);
        assertEquals(1, r.sidoCode());
        assertFalse(r.items().isEmpty());
    }

    @Test
    void 전국_추천은_시도당_2곳_이하이고_시도_이름과_설명이_붙는다() {
        RoomTasteService.Recommendations r = service.recommendAll(roomId, "rt_a");
        assertEquals("ALL", r.scope());
        assertEquals(0, r.sidoCode());
        assertFalse(r.items().isEmpty());
        assertTrue(r.items().size() <= RoomTasteService.RECOMMEND);
        r.items().stream().collect(java.util.stream.Collectors.groupingBy(RoomTasteService.Pick::sidoCode))
                .values().forEach(list -> assertTrue(list.size() <= RoomTasteService.PER_SIDO));
        assertTrue(r.items().stream().allMatch(p -> p.sidoName() != null && !p.sidoName().isBlank()));
        assertTrue(r.items().stream().allMatch(p -> p.aiReason() != null && !p.aiReason().isBlank()));
        assertTrue(r.aiSummary() != null && !r.aiSummary().isBlank());
    }

    @Test
    void sidoCode가_ALL이면_전국으로_처리한다() {
        assertEquals("ALL", service.recommend(roomId, "rt_b", "ALL", null, null).scope());
        assertEquals("ALL", service.recommend(roomId, "rt_b", null, "all", null).scope());
        assertEquals("REGION", service.recommend(roomId, "rt_b", "1", null, null).scope());
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> service.recommend(roomId, "rt_b", "abc", null, null)).getStatus());
    }
}
