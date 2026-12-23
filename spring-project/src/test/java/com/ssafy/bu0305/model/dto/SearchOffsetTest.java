package com.ssafy.bu0305.model.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SearchOffsetTest {

    /** 페이지 번호가 아주 커도 음수 OFFSET 이 되지 않는다 */
    @Test
    void hugePage_doesNotOverflow() {
        BoardSearch cond = new BoardSearch();
        cond.setPage(Integer.MAX_VALUE);
        cond.setSize(50);
        assertEquals((Integer.MAX_VALUE - 1L) * 50, cond.getOffset());
    }
}
