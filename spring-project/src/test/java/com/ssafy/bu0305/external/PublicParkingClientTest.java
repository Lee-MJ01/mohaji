package com.ssafy.bu0305.external;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

import com.ssafy.bu0305.external.PublicParkingClient.PageResult;
import com.ssafy.bu0305.external.PublicParkingClient.PublicParking;

class PublicParkingClientTest {

    @Test
    void 실제_최상위_header_body_응답에서_totalCount와_주차장_요금을_해석한다() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(queryParam("serviceKey", "RAW%2BKEY"))
                .andExpect(queryParam("pageNo", "1"))
                .andExpect(queryParam("numOfRows", "1000"))
                .andExpect(queryParam("type", "json"))
                .andRespond(withSuccess("""
                        {
                          "header": {"resultCode": "00", "resultMsg": "NORMAL_SERVICE"},
                          "body": {
                            "items": {
                              "item": [
                                {
                                  "prkplceNm": "경복궁 공영주차장",
                                  "rdnmadr": "서울 종로구 사직로 161",
                                  "latitude": "37.5790",
                                  "longitude": "126.9790",
                                  "parkingchrgeInfo": "유료",
                                  "basicTime": "30",
                                  "basicCharge": "1,000",
                                  "addUnitTime": "10",
                                  "addUnitCharge": "500",
                                  "dayCmmtkt": "10000"
                                },
                                {
                                  "prkplceNm": "마을 무료주차장",
                                  "lnmadr": "경북 경주시 1",
                                  "latitude": "35.84",
                                  "longitude": "129.22",
                                  "parkingchrgeInfo": "무료"
                                },
                                {
                                  "prkplceNm": "요금 깨진 주차장",
                                  "latitude": "35.84",
                                  "longitude": "129.22",
                                  "parkingchrgeInfo": "유료",
                                  "basicCharge": "알수없음"
                                }
                              ]
                            },
                            "totalCount": 19699,
                            "numOfRows": 1000,
                            "pageNo": 1
                          }
                        }
                        """, MediaType.APPLICATION_JSON));

        PageResult page = new PublicParkingClient(builder.build()).fetchPage(1, 1000, "RAW%2BKEY");

        assertEquals(19699, page.totalCount());
        assertEquals(3, page.items().size());
        PublicParking paid = page.items().get(0);
        assertEquals("경복궁 공영주차장", paid.name());
        assertFalse(paid.fee().free());
        assertEquals(30, paid.fee().basicMinutes());
        assertEquals(1000, paid.fee().basicFee());
        assertEquals(10, paid.fee().unitMinutes());
        assertEquals(500, paid.fee().unitFee());
        assertEquals(10000, paid.fee().dayFee());

        assertTrue(page.items().get(1).fee().free());
        assertEquals(0, page.items().get(1).fee().basicFee());
        assertNull(page.items().get(2).fee());
        server.verify();
    }

    @Test
    void response로_감싼_형태와_items_배열_단건_NODATA를_모두_처리한다() {
        Map<String, Object> wrappedArray = Map.of("response", Map.of(
                "header", Map.of("resultCode", "00"),
                "body", Map.of("totalCount", "2", "items", List.of(
                        Map.of("prkplceNm", "단건주차장", "latitude", "37.5", "longitude", "127.0",
                                "parkingchrgeInfo", "유료", "basicTime", "60", "basicCharge", "2000")))));
        PageResult arr = PublicParkingClient.parsePage(wrappedArray);
        assertEquals(2, arr.totalCount());
        assertEquals(1, arr.items().size());
        assertNotNull(arr.items().get(0).fee());

        Map<String, Object> topSingle = Map.of(
                "header", Map.of("resultCode", "00"),
                "body", Map.of("items", Map.of("item", Map.of(
                        "prkplceNm", "단건", "latitude", "37.5", "longitude", "127.0",
                        "parkingchrgeInfo", "무료"))));
        assertEquals(1, PublicParkingClient.parse(topSingle).size());

        Map<String, Object> noData = Map.of(
                "header", Map.of("resultCode", "03", "resultMsg", "NODATA_ERROR"));
        PageResult empty = PublicParkingClient.parsePage(noData);
        assertTrue(empty.items().isEmpty());
        assertEquals(0, empty.totalCount());
    }
}
