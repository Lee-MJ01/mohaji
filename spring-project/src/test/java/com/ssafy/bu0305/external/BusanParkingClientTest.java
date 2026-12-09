package com.ssafy.bu0305.external;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.external.PublicParkingClient.PageResult;
import com.ssafy.bu0305.external.PublicParkingClient.PublicParking;
import com.ssafy.bu0305.model.dto.ParkingDtos.ParkingFee;

class BusanParkingClientTest {

    @Test
    void parsePage_parsesBusanPaidFreeAndDayCapRows() {
        Map<String, Object> raw = Map.of(
                "response", Map.of(
                        "header", Map.of("resultCode", "00"),
                        "body", Map.of(
                                "totalCount", "2",
                                "items", Map.of(
                                        "item", List.of(
                                                Map.of(
                                                        "pkNam", "해운대광장 공영주차장",
                                                        "doroAddr", "부산 해운대구 구남로 1",
                                                        "xCdnt", "35.1587",
                                                        "yCdnt", "129.1604",
                                                        "tenMin", "300",
                                                        "ftDay", "8000"),
                                                Map.of(
                                                        "pkNam", "송정 무료 공영주차장",
                                                        "jibunAddr", "부산 해운대구 송정동 1",
                                                        "xCdnt", "129.199",
                                                        "yCdnt", "35.178",
                                                        "tenMin", "0",
                                                        "ftDay", "0"))))));

        PageResult res = BusanParkingClient.parsePage(raw);
        assertThat(res.totalCount()).isEqualTo(2);
        assertThat(res.items()).hasSize(2);

        PublicParking paid = res.items().get(0);
        assertThat(paid.name()).isEqualTo("해운대광장 공영주차장");
        assertThat(paid.lat()).isEqualTo(35.1587);
        assertThat(paid.lng()).isEqualTo(129.1604);
        assertThat(paid.fee()).isNotNull();
        assertThat(paid.fee().free()).isFalse();
        assertThat(ParkingFee.estimate(paid.fee(), 60)).isEqualTo(1800);
        assertThat(ParkingFee.estimate(paid.fee(), 600)).isEqualTo(8000);

        PublicParking free = res.items().get(1);
        // xCdnt/yCdnt 가 뒤바뀐 행도 위도·경도 순으로 보정된다
        assertThat(free.lat()).isEqualTo(35.178);
        assertThat(free.lng()).isEqualTo(129.199);
        assertThat(free.fee().free()).isTrue();
        assertThat(ParkingFee.estimate(free.fee(), 120)).isZero();
    }

    @Test
    void parsePage_returnsEmptyWhenResultCodeIsNot00() {
        Map<String, Object> raw = Map.of("response", Map.of("header", Map.of("resultCode", "03")));
        PageResult res = BusanParkingClient.parsePage(raw);
        assertThat(res.items()).isEmpty();
        assertThat(res.totalCount()).isZero();
    }
}
