package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.ssafy.bu0305.model.dto.RouteDtos.RouteLeg;
import com.ssafy.bu0305.model.mapper.RouteCacheMapper;

import tools.jackson.databind.json.JsonMapper;

class DbRouteStoreTest {

    @Test
    void 저장을_끄면_DB를_읽지도_쓰지도_않는다() {
        var disabled = new DbRouteStore(mapper, JsonMapper.builder().build(), false);
        assertTrue(disabled.find("CAR:a>b").isEmpty());
        disabled.save("CAR:a>b", new RouteLeg("CAR", 10, 1000, null, List.of(), false));
        org.mockito.Mockito.verifyNoInteractions(mapper);
    }

    private final RouteCacheMapper mapper = mock(RouteCacheMapper.class);
    private final DbRouteStore store = new DbRouteStore(mapper, JsonMapper.builder().build(), true);

    @Test
    void 저장한_JSON_을_그대로_다시_읽는다() {
        RouteLeg leg = new RouteLeg("TRANSIT", 25, 3200, 1500, List.of(new double[] { 37.5, 127.0 }, new double[] { 37.6, 127.1 }), false);
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);

        store.save("TRANSIT:a>b", leg);
        verify(mapper).insert(eq("TRANSIT:a>b"), body.capture());
        when(mapper.find("TRANSIT:a>b")).thenReturn(body.getValue());
        RouteLeg back = store.find("TRANSIT:a>b").orElseThrow();

        assertEquals("TRANSIT", back.mode());
        assertEquals(25, back.minutes());
        assertEquals(1500, back.fare());
        assertArrayEquals(new double[] { 37.6, 127.1 }, back.path().get(1));
    }

    @Test
    void 추정값은_저장하지_않는다() {
        store.save("CAR:a>b", new RouteLeg("CAR", 10, 1000, null, List.of(), true));

        verify(mapper, never()).insert(anyString(), any());
    }

    @Test
    void DB_가_실패하거나_JSON_이_깨졌으면_없는_것으로() {
        when(mapper.find("x")).thenThrow(new RuntimeException("db down"));
        when(mapper.find("y")).thenReturn("{깨진");

        assertTrue(store.find("x").isEmpty());
        assertTrue(store.find("y").isEmpty());
    }
}
