package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.model.dto.Member;

/** 회원이 탈퇴하면 그 회원이 누른 핫플 좋아요도 수에서 빠진다 */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@Transactional
class WithdrawLikeCountTest {

    @Autowired
    MemberService members;
    @Autowired
    HotplaceService hotplaces;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void withdraw_removesHotplaceLikes() {
        jdbc.update("INSERT INTO members (user_id, user_pw, user_name, email_id, email_domain)"
                + " VALUES ('wd_like', 'x', '탈퇴', 'wd_like', 'example.com')");
        int id = jdbc.queryForObject("SELECT MIN(hotplace_id) FROM hotplaces", Integer.class);
        int before = count(id);
        Member me = new Member();
        me.setUserId("wd_like");
        hotplaces.like(me, id, true);
        assertEquals(before + 1, count(id));

        members.withdraw("wd_like");
        assertEquals(before, count(id));
    }

    private int count(int id) {
        return jdbc.queryForObject("SELECT like_count FROM hotplaces WHERE hotplace_id = ?", Integer.class, id);
    }
}
