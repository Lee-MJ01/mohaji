package com.ssafy.bu0305.controller.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

class PublicConfigRestControllerTest {

    @Test
    void 키가_비어있으면_null을_내려준다() {
        PublicConfigRestController empty = new PublicConfigRestController("");
        Map<String, Object> body = empty.publicConfig();
        assertTrue(body.containsKey("kakaoJsKey"));
        assertNull(body.get("kakaoJsKey"));

        PublicConfigRestController blank = new PublicConfigRestController("   ");
        assertNull(blank.publicConfig().get("kakaoJsKey"));
    }

    @Test
    void 키가_설정되어_있으면_앞뒤_공백을_빼고_내려준다() {
        PublicConfigRestController ctrl = new PublicConfigRestController("  test-public-js-key  ");
        assertEquals("test-public-js-key", ctrl.publicConfig().get("kakaoJsKey"));
    }
}
