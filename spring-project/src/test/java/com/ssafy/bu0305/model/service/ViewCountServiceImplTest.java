package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.auth.Viewer;
import com.ssafy.bu0305.model.dto.ViewTarget;

/** 로컬 DB 필요 (테스트 후 롤백) : 샘플 게시글 1번으로 조회수 규칙 확인 */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@Transactional
class ViewCountServiceImplTest {

    @Autowired
    ViewCountService service;
    @Autowired
    JdbcTemplate jdbc;

    private static final Viewer ALICE = new Viewer("s:test-alice", true);
    private static final Viewer BOB = new Viewer("m:test-bob", true);

    private int hit() {
        return jdbc.queryForObject("SELECT hit FROM boards WHERE board_id = 1", Integer.class);
    }

    private int engaged() {
        return jdbc.queryForObject("SELECT engaged_hit FROM boards WHERE board_id = 1", Integer.class);
    }

    @Test
    void 첫_조회는_세고_같은_시청자의_재조회는_세지_않는다() {
        int before = hit();

        assertTrue(service.countView(ViewTarget.BOARD, 1, ALICE));
        assertFalse(service.countView(ViewTarget.BOARD, 1, ALICE));

        assertEquals(before + 1, hit());
    }

    @Test
    void 다른_시청자는_따로_센다() {
        int before = hit();

        service.countView(ViewTarget.BOARD, 1, ALICE);
        service.countView(ViewTarget.BOARD, 1, BOB);

        assertEquals(before + 2, hit());
    }

    @Test
    void 사람이_아닌_요청은_세지_않는다() {
        int before = hit();

        assertFalse(service.countView(ViewTarget.BOARD, 1, new Viewer("bot", false)));
        assertFalse(service.countView(ViewTarget.BOARD, 1, null));

        assertEquals(before, hit());
    }

    @Test
    void 참여_조회는_조회_기록이_있어야_하고_한_번만_센다() {
        int before = engaged();

        assertFalse(service.countEngaged(ViewTarget.BOARD, 1, ALICE), "조회 전에는 세지 않음");
        service.countView(ViewTarget.BOARD, 1, ALICE);
        assertTrue(service.countEngaged(ViewTarget.BOARD, 1, ALICE));
        assertFalse(service.countEngaged(ViewTarget.BOARD, 1, ALICE), "같은 조회 기록은 한 번만");

        assertEquals(before + 1, engaged());
    }

    @Test
    void 대상마다_자기_테이블에_센다() {
        int before = jdbc.queryForObject("SELECT hit FROM plans WHERE plan_id = 1", Integer.class);

        service.countView(ViewTarget.PLAN, 1, ALICE);

        assertEquals(before + 1, jdbc.queryForObject("SELECT hit FROM plans WHERE plan_id = 1", Integer.class));
    }

    @Test
    void 구간은_30분_단위로_내림한다() {
        assertEquals(LocalDateTime.of(2026, 11, 27, 10, 30), ViewCountServiceImpl.slotStart(LocalDateTime.of(2026, 11, 27, 10, 47, 12)));
        assertEquals(LocalDateTime.of(2026, 11, 27, 10, 0), ViewCountServiceImpl.slotStart(LocalDateTime.of(2026, 11, 27, 10, 29, 59)));
    }
}
