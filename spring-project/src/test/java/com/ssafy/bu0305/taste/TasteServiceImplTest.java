package com.ssafy.bu0305.taste;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.model.service.MemberService;

/** 취향 저장·조회 (로컬 MySQL 필요, 테스트 후 롤백) */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@Transactional
class TasteServiceImplTest {

    @Autowired
    TasteService service;
    @Autowired
    MemberService members;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        for (String id : new String[] { "ts_a", "ts_b", "ts_c" }) {
            jdbc.update("INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain) VALUES (?, ?, 'x', ?, 'test.com')",
                    id, id, id);
        }
    }

    @Test
    void 질문에는_어느_쪽이_플러스인지_안_보낸다() {
        Map<String, Object> q = service.questions();
        List<?> qs = (List<?>) q.get("questions");
        assertEquals(12, qs.size());
        assertEquals(false, ((Map<?, ?>) qs.get(0)).containsKey("aRight"));
        assertEquals(6, ((List<?>) q.get("axes")).size());
    }

    @Test
    void 저장하면_점수와_유형이_같이_남고_다시_하면_덮어쓴다() {
        assertNull(service.mine("ts_a"));
        TasteProfile p = service.save("ts_a", "BBBABBAAAA--"); // 여유 2, 힐링 2, 도시 2 ...
        assertEquals(-100, p.scores().get("pace"));
        assertEquals("BBBABBAAAA--", p.answers());
        assertNotNull(p.typeName());

        TasteProfile again = service.save("ts_a", "AAAAAAAAAAAA");
        assertEquals("AAAAAAAAAAAA", service.mine("ts_a").answers());
        assertEquals(again.scores(), service.mine("ts_a").scores());
    }

    @Test
    void 여럿_조회는_한_사람만_답은_빼고() {
        service.save("ts_a", "AAAAAAAAAAAA");
        service.save("ts_c", "BBBBBBBBBBBB");
        List<TasteProfile> list = service.profiles(List.of("ts_a", "ts_b", "ts_c"));
        assertEquals(2, list.size());
        list.forEach(p -> assertNull(p.answers()));
        assertEquals(List.of(), service.profiles(List.of()));
    }

    @Test
    void 지우기와_탈퇴() {
        service.save("ts_a", "AAAAAAAAAAAA");
        service.reset("ts_a");
        assertNull(service.mine("ts_a"));

        service.save("ts_b", "AAAAAAAAAAAA");
        members.withdraw("ts_b");
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM user_tastes WHERE user_id = 'ts_b'", Integer.class));
    }

    @Test
    void 예전_질문_목록의_결과는_없는_것으로() {
        // 같은 트랜잭션에서 저장 후 고치면 MyBatis 캐시가 예전 줄을 돌려주므로 처음부터 예전 버전으로 넣는다
        jdbc.update("INSERT INTO user_tastes (user_id, question_set, answers) VALUES ('ts_a', 0, 'AAAAAAAAAAAA')");
        assertNull(service.mine("ts_a"));
        assertEquals(0, service.profiles(List.of("ts_a")).size());
    }
}
