package com.ssafy.bu0305.ai.receipt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.ai.config.AiProperties;

/** 영수증 읽기 결과 파싱·검증 (모델 호출 없이 응답 텍스트만으로) */
class ReceiptReaderTest {

    @Test
    void 정상_응답을_읽는다() {
        String raw = """
                {"storeName":"해운대 횟집","totalAmount":59000,"date":"2026-12-05","category":"FOOD",
                 "items":[{"name":"모듬회 대","amount":45000},{"name":"소주","amount":12000},{"name":"공기밥","amount":2000}]}
                """;
        ReceiptReading r = ReceiptReader.parse(raw).orElseThrow();
        assertEquals("해운대 횟집", r.storeName());
        assertEquals(59000, r.amount());
        assertEquals(LocalDate.of(2026, 12, 5), r.spentDate());
        assertEquals("FOOD", r.category());
        assertEquals(3, r.items().size());
    }

    @Test
    void 코드블록과_앞뒤_설명이_붙어도_JSON만_뽑는다() {
        String raw = "읽었어요:\n```json\n{\"storeName\":\"카페\",\"totalAmount\":\"12,500원\",\"date\":\"2026.12.01\",\"category\":\"food\"}\n```";
        ReceiptReading r = ReceiptReader.parse(raw).orElseThrow();
        assertEquals(12500, r.amount());
        assertEquals(LocalDate.of(2026, 12, 1), r.spentDate());
        assertEquals("FOOD", r.category());
    }

    @Test
    void 금액이_범위를_벗어나면_버린다() {
        assertNull(ReceiptReader.toAmount(0));
        assertNull(ReceiptReader.toAmount(-500));
        assertNull(ReceiptReader.toAmount(100_000_000));
        assertNull(ReceiptReader.toAmount("abc"));
        assertEquals(99_999_999, ReceiptReader.toAmount(99_999_999));
        assertEquals(1500, ReceiptReader.toAmount("1,500"));
    }

    @Test
    void 날짜_파싱_실패는_null() {
        assertNull(ReceiptReader.toDate("어제"));
        assertNull(ReceiptReader.toDate("2026-13-45"));
        assertNull(ReceiptReader.toDate(null));
        assertEquals(LocalDate.of(2026, 12, 5), ReceiptReader.toDate("2026/12/05 19:42"));
    }

    @Test
    void 분류가_범위_밖이면_ETC() {
        assertEquals("ETC", ReceiptReader.toCategory("SHOPPING"));
        assertEquals("ETC", ReceiptReader.toCategory(null));
        assertEquals("LODGING", ReceiptReader.toCategory(" lodging "));
    }

    @Test
    void 총액이_있으면_품목_합이_달라도_총액_우선() {
        String raw = "{\"totalAmount\":50000,\"items\":[{\"name\":\"a\",\"amount\":10000},{\"name\":\"b\",\"amount\":5000}]}";
        assertEquals(50000, ReceiptReader.parse(raw).orElseThrow().amount());
    }

    @Test
    void 총액이_없고_품목만_있으면_품목_합으로_대신() {
        String raw = "{\"storeName\":\"식당\",\"items\":[{\"name\":\"a\",\"amount\":10000},{\"name\":\"b\",\"amount\":5000}]}";
        assertEquals(15000, ReceiptReader.parse(raw).orElseThrow().amount());
    }

    @Test
    void 영수증이_아니거나_깨진_응답은_empty() {
        assertTrue(ReceiptReader.parse(null).isEmpty());
        assertTrue(ReceiptReader.parse("").isEmpty());
        assertTrue(ReceiptReader.parse("영수증이 아니에요").isEmpty());
        assertTrue(ReceiptReader.parse("{깨진 json").isEmpty());
        assertTrue(ReceiptReader.parse("{\"storeName\":null,\"totalAmount\":null,\"date\":null,\"items\":[]}").isEmpty());
    }

    @Test
    void 품목은_30개까지만() {
        StringBuilder sb = new StringBuilder("{\"totalAmount\":1000,\"items\":[");
        for (int i = 0; i < 40; i++) {
            sb.append(i == 0 ? "" : ",").append("{\"name\":\"p").append(i).append("\",\"amount\":10}");
        }
        sb.append("]}");
        assertEquals(30, ReceiptReader.parse(sb.toString()).orElseThrow().items().size());
    }

    @Test
    void 키가_없으면_읽지_않고_empty() {
        ReceiptReader reader = new ReceiptReader(new AiProperties("", "m", 500, 6, 10), null, "");
        assertFalse(reader.available());
        Optional<ReceiptReading> out = reader.read(new byte[] { 1, 2, 3 }, "image/png");
        assertTrue(out.isEmpty());
    }
}
