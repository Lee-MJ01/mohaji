package com.ssafy.bu0305.external;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.exception.ExternalApiException;
import com.ssafy.bu0305.model.dto.TransitDtos.TransitOption;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** 2026-11-30 실제 TAGO 응답 모양 그대로 (열차는 소문자 필드·문자열 시각, 버스·항공은 카멜 필드·숫자 시각) */
class TagoClientTest {

    private final JsonMapper json = JsonMapper.builder().build();

    private Map<String, Object> read(String s) {
        return json.readValue(s, new TypeReference<Map<String, Object>>() { });
    }

    private String wrap(String items) {
        return "{ \"response\": { \"header\": { \"resultCode\": \"00\", \"resultMsg\": \"NORMAL SERVICE.\" },"
                + " \"body\": { \"items\": " + items + ", \"totalCount\": 1 } } }";
    }

    @Test
    void 열차_시간표() {
        List<Map<String, Object>> items = TagoClient.items(read(wrap("""
                { "item": [ { "trainno": "00001", "traingradename": "KTX", "depplacename": "서울", "arrplacename": "부산",
                  "depplandtime": "20261201051300", "arrplandtime": "20261201075000", "adultcharge": "54400" } ] }""")));
        TransitOption o = TagoClient.toOption("TRAIN", items.get(0), null, null);

        assertEquals("KTX", o.carrier());
        assertEquals("00001", o.vehicleNo());
        assertEquals(LocalDateTime.of(2026, 12, 1, 5, 13), o.depTime());
        assertEquals(157, o.minutes());
        assertEquals(54400, o.fare());
    }

    @Test
    void 고속버스는_숫자_시각과_카멜_필드() {
        List<Map<String, Object>> items = TagoClient.items(read(wrap("""
                { "item": { "routeId": "NAEK010700", "depPlaceNm": "서울경부", "arrPlaceNm": "부산",
                  "depPlandTime": 202612010100, "arrPlandTime": 202612010500, "charge": 51900, "gradeNm": "심야우등" } }""")));
        TransitOption o = TagoClient.toOption("EXPRESS", items.get(0), null, null);

        assertEquals(1, items.size()); // 한 건이면 객체로 온다
        assertEquals("심야우등", o.carrier());
        assertEquals("서울경부", o.depName());
        assertEquals(240, o.minutes());
        assertEquals(51900, o.fare());
    }

    @Test
    void 자정_도착을_24시로_주면_다음_날_0시_범위_밖_값은_그_시각만_비운다() {
        // 2026-12-02 실제 응답 : 서울경부 → 부산 19:50 출발 "arrPlandTime": 202612022400 (예전엔 예외로 시간표 전체가 500)
        assertEquals(LocalDateTime.of(2026, 12, 3, 0, 0), TagoClient.time(202612022400L));
        assertEquals(LocalDateTime.of(2027, 1, 1, 0, 0), TagoClient.time("202612312400"));
        assertNull(TagoClient.time("202612022410"));
        assertNull(TagoClient.time("202612022500"));
        assertNull(TagoClient.time("202602300900")); // 2월 30일
        List<Map<String, Object>> items = TagoClient.items(read(wrap("""
                { "item": { "depPlandTime": 202612021950, "arrPlandTime": 202612022400, "charge": 43300, "gradeNm": "우등" } }""")));
        assertEquals(250, TagoClient.toOption("EXPRESS", items.get(0), "서울경부", "부산").minutes());
    }

    @Test
    void 시외버스는_이름이_없어_요청한_이름을_쓴다() {
        TransitOption o = TagoClient.toOption("INTERCITY", TagoClient.items(read(wrap("""
                { "item": [ { "routeId": "NAIRT1", "depPlandTime": 20261130115000, "arrPlandTime": 20261130143100,
                  "charge": 15200, "gradeNm": "우등" } ] }"""))).get(0), "동서울", "속초");

        assertEquals("동서울", o.depName());
        assertEquals("속초", o.arrName());
        assertEquals(161, o.minutes());
    }

    @Test
    void 항공은_항공사_편명_일반석_요금_0원이면_null() {
        TransitOption o = TagoClient.toOption("AIR", TagoClient.items(read(wrap("""
                { "item": [ { "airlineNm": "에어부산", "vihicleId": "BX8031", "depAirportNm": "김포", "arrAirportNm": "김해",
                  "depPlandTime": 202612010720, "arrPlandTime": 202612010835, "economyCharge": 0 } ] }"""))).get(0), null, null);

        assertEquals("에어부산", o.carrier());
        assertEquals("BX8031", o.vehicleNo());
        assertEquals(75, o.minutes());
        assertNull(o.fare());
    }

    @Test
    void 결과가_없으면_빈_목록_오류_코드면_예외() {
        assertEquals(0, TagoClient.items(read(wrap("\"\""))).size());
        assertThrows(ExternalApiException.class, () -> TagoClient.items(read(
                "{ \"response\": { \"header\": { \"resultCode\": \"03\", \"resultMsg\": \"NO_DATA\" } } }")));
        assertNull(TagoClient.time("2026"));
    }

    @Test
    void 오류_원문은_응답에서_빼고_로그의_키를_가린다() {
        var error = assertThrows(ExternalApiException.class, () -> TagoClient.items(read(
                "{\"response\":{\"header\":{\"resultCode\":\"03\",\"resultMsg\":\"UPSTREAM_DETAIL\"}}}")));
        assertEquals("교통편 정보를 불러오지 못했어요.", error.getMessage());
        assertEquals("요청 거절 [가림] [가림]", TagoClient.safeResultMessage("요청 거절 demo%2Bkey demo+key", "demo%2Bkey"));
    }

}
