package com.ssafy.bu0305.model.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

/** 프론트 utils/plan.js regionKey() 와 같은 규칙 (plan.spec.js 에도 같은 사례) */
class RegionKeyTest {

    @Test
    void 특별_광역시와_세종은_시_단위로_묶는다() {
        assertEquals(RegionKey.of(1, 3), RegionKey.of(1, 24));   // 서울 강남구 = 서울 중구
        assertEquals(new RegionKey(8, null), RegionKey.of(8, 1)); // 세종
        assertEquals("서울", RegionKey.name(1, "서울", "강남구"));
    }

    @Test
    void 도는_시_군_단위로_묶는다() {
        assertNotEquals(RegionKey.of(35, 2), RegionKey.of(35, 23)); // 경북 경주시 ≠ 포항시
        assertEquals(new RegionKey(31, 13), RegionKey.of(31, 13));
        assertEquals("경주시", RegionKey.name(35, "경상북도", "경주시"));
        assertEquals("경상북도", RegionKey.name(35, "경상북도", null)); // 구군 이름이 없으면 시도 이름
    }
}
