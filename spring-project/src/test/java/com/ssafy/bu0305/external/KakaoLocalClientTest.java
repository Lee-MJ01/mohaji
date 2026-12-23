package com.ssafy.bu0305.external;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.ssafy.bu0305.external.KakaoLocalClient.LocalAddress;
import com.ssafy.bu0305.external.KakaoLocalClient.LocalPlace;
import com.ssafy.bu0305.external.KakaoLocalClient.NearPlace;

class KakaoLocalClientTest {

    @Test
    void 지도_범위와_중심을_카카오에_함께_보낸다() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        String rect = "128.9,35.0,129.2,35.4";
        server.expect(queryParam("rect", rect))
                .andExpect(queryParam("x", "129.0000000"))
                .andExpect(queryParam("y", "35.2000000"))
                .andExpect(queryParam("sort", "distance"))
                .andRespond(withSuccess("{\"documents\":[]}", MediaType.APPLICATION_JSON));

        assertTrue(new KakaoLocalClient(builder.build()).search("카페", 35.2, 129.0, rect, 15, "unused").isEmpty());
        server.verify();
    }

    @Test
    void 키워드_검색_결과_분류_마지막_마디_숙박_주소_앞_두_마디() {
        Map<String, Object> res = Map.of("documents", List.of(
                Map.of("id", "26338954", "place_name", "라한셀렉트 경주", "category_name", "여행 > 숙박 > 호텔",
                        "category_group_code", "AD5", "address_name", "경북 경주시 신평동 410-2",
                        "road_address_name", "경북 경주시 보문로 338", "x", "129.2843", "y", "35.8418", "distance", "1234"),
                Map.of("id", "1", "place_name", "좌표 없음"),
                Map.of("id", "2", "place_name", "행궁동 카페", "category_name", "음식점 > 카페", "category_group_code", "CE7",
                        "address_name", "경기 수원시 팔달구 신풍동 1", "road_address_name", "", "x", "127.01", "y", "37.28",
                        "distance", "")));

        List<LocalPlace> list = KakaoLocalClient.parseSearch(res);

        assertEquals(2, list.size()); // 좌표 없는 곳은 뺀다
        LocalPlace hotel = list.get(0);
        assertEquals("라한셀렉트 경주", hotel.name());
        assertEquals("경북 경주시 보문로 338", hotel.addr()); // 도로명 우선
        assertEquals("호텔", hotel.category());
        assertTrue(hotel.lodging());
        assertEquals("AD5", hotel.group());
        assertEquals("여행 > 숙박 > 호텔", hotel.path());
        assertEquals(35.8418, hotel.lat());
        assertEquals("경북", hotel.region1());
        assertEquals("경주시", hotel.region2());
        assertEquals(1234, hotel.distance());
        LocalPlace cafe = list.get(1);
        assertFalse(cafe.lodging());
        assertEquals("경기 수원시 팔달구 신풍동 1", cafe.addr()); // 도로명이 비면 지번
        assertNull(cafe.distance());
    }

    @Test
    void 좌표_주소는_건물_이름_우선_행정구역은_지번_주소에서() {
        Map<String, Object> res = Map.of("documents", List.of(Map.of(
                "road_address", Map.of("address_name", "서울 종로구 사직로 161", "building_name", "경복궁",
                        "region_1depth_name", "서울", "region_2depth_name", "종로구"),
                "address", Map.of("address_name", "서울 종로구 세종로 1-91", "region_1depth_name", "서울", "region_2depth_name", "종로구"))));

        LocalAddress a = KakaoLocalClient.parseAddress(res);

        assertEquals("경복궁", a.name());
        assertEquals("서울 종로구 사직로 161", a.addr());
        assertEquals("서울", a.region1());
        assertEquals("종로구", a.region2());
    }

    @Test
    void 도로명이_없으면_지번_주소가_이름_결과_없으면_null() {
        Map<String, Object> res = Map.of("documents", List.of(Map.of(
                "address", Map.of("address_name", "경기 수원시 팔달구 남창동 1", "region_1depth_name", "경기", "region_2depth_name", "수원시 팔달구"))));
        LocalAddress a = KakaoLocalClient.parseAddress(res);
        assertEquals("경기 수원시 팔달구 남창동 1", a.name());
        assertEquals("수원시 팔달구", a.region2());

        assertNull(KakaoLocalClient.parseAddress(Map.of("documents", List.of())));
    }

    @Test
    void 행정구역은_법정동_우선() {
        Map<String, Object> res = Map.of("documents", List.of(
                Map.of("region_type", "H", "address_name", "강원특별자치도 강릉시 주문진읍", "region_1depth_name", "강원특별자치도", "region_2depth_name", "강릉시"),
                Map.of("region_type", "B", "address_name", "강원특별자치도 강릉시 주문진읍 교항리", "region_1depth_name", "강원특별자치도", "region_2depth_name", "강릉시")));
        LocalAddress a = KakaoLocalClient.parseRegion(res);
        assertEquals("강원특별자치도 강릉시 주문진읍 교항리", a.addr());
        assertNull(KakaoLocalClient.parseRegion(Map.of("documents", List.of())));
    }

    @Test
    void 카테고리_검색은_PK6_거리순으로_요청하고_NearPlace를_돌려준다() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(queryParam("category_group_code", "PK6"))
                .andExpect(queryParam("x", "126.9770000"))
                .andExpect(queryParam("y", "37.5796000"))
                .andExpect(queryParam("radius", "500"))
                .andExpect(queryParam("size", "5"))
                .andExpect(queryParam("sort", "distance"))
                .andRespond(withSuccess("""
                        {"documents":[
                          {"id":"101","place_name":"경복궁 주차장","road_address_name":"서울 종로구 사직로 161",
                           "address_name":"서울 종로구 세종로 1-1","x":"126.9790","y":"37.5790","distance":"120",
                           "place_url":"http://place.map.kakao.com/101"},
                          {"id":"102","place_name":"좌표 없음"}
                        ]}
                        """, MediaType.APPLICATION_JSON));

        List<NearPlace> list = new KakaoLocalClient(builder.build())
                .categorySearch("PK6", 37.5796, 126.9770, 500, 5, "unused");

        assertEquals(1, list.size());
        NearPlace lot = list.get(0);
        assertEquals("101", lot.id());
        assertEquals("경복궁 주차장", lot.name());
        assertEquals("서울 종로구 사직로 161", lot.addr());
        assertEquals(120, lot.distance());
        assertEquals("http://place.map.kakao.com/101", lot.placeUrl());
        server.verify();
    }
}
