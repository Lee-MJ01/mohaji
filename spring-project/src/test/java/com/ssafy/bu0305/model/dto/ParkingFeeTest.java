package com.ssafy.bu0305.model.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.model.dto.ParkingDtos.ParkingFee;

class ParkingFeeTest {

    @Test
    void 무료_주차장은_체류_시간과_관계없이_0원() {
        ParkingFee free = new ParkingFee(true, 30, 0, 10, 0, null);
        assertEquals(0, ParkingFee.estimate(free, 120));
        assertEquals(0, ParkingFee.estimate(new ParkingFee(true, null, null, null, null, null), 60));
    }

    @Test
    void 기본시간_이내는_기본요금만_부과한다() {
        ParkingFee fee = new ParkingFee(false, 30, 1000, 10, 500, 10000);
        assertEquals(1000, ParkingFee.estimate(fee, 20));
        assertEquals(1000, ParkingFee.estimate(fee, 30));
    }

    @Test
    void 기본시간_초과는_단위시간_올림으로_추가요금을_더한다() {
        ParkingFee fee = new ParkingFee(false, 30, 1000, 10, 500, 15000);
        // 초과 31분 → ceil(31/10) = 4단위 → 1000 + 2000 = 3000
        assertEquals(3000, ParkingFee.estimate(fee, 61));
        // 초과 30분 → ceil(30/10) = 3단위 → 1000 + 1500 = 2500
        assertEquals(2500, ParkingFee.estimate(fee, 60));
    }

    @Test
    void 일일권_요금이_있으면_그_이하로_제한한다() {
        ParkingFee fee = new ParkingFee(false, 30, 1000, 10, 500, 10000);
        // 480분 계산값 23,500원 → 일일권 10,000원 상한
        assertEquals(10000, ParkingFee.estimate(fee, 480));
    }

    @Test
    void 추가요금_칸이_비면_기본시간_요금이_반복된다고_본다() {
        ParkingFee zeroUnit = new ParkingFee(false, 30, 2000, 0, 500, 10000);
        ParkingFee nullUnit = new ParkingFee(false, 30, 2000, null, 500, null);
        assertEquals(8000, ParkingFee.estimate(zeroUnit, 120));
        assertEquals(8000, ParkingFee.estimate(nullUnit, 120));
        assertEquals(10000, ParkingFee.estimate(zeroUnit, 300)); // 1일권 상한
        // 기본 시간도 없으면 기본 요금만
        assertEquals(2000, ParkingFee.estimate(new ParkingFee(false, null, 2000, null, null, null), 120));
    }

    @Test
    void 요금_정보가_없으면_null을_돌려준다() {
        assertNull(ParkingFee.estimate(null, 60));
        assertNull(ParkingFee.estimate(new ParkingFee(false, 30, null, 10, 500, null), 60));
    }
}
