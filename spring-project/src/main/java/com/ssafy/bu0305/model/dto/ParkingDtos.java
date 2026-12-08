package com.ssafy.bu0305.model.dto;

import java.util.List;

/** 주변 주차장·예상 주차비 API 응답 DTO */
public final class ParkingDtos {

    private ParkingDtos() {
    }

    /**
     * 주차장 요금 정보 (공공데이터 전국주차장정보표준데이터 기준).
     * free = true(무료) | false(유료/혼합) | null(불명).
     */
    public record ParkingFee(Boolean free, Integer basicMinutes, Integer basicFee, Integer unitMinutes, Integer unitFee,
            Integer dayFee) {

        /**
         * 체류 시간(분)에 대한 예상 주차 요금 계산.
         * 공식: 기본요금 + ceil(max(0, stay - 기본시간) / 단위시간) * 단위요금, 1일권이 있으면 그 이하로 제한.
         * 무료면 0, 요금 정보가 없으면 null.
         */
        public static Integer estimate(ParkingFee fee, int stayMinutes) {
            if (fee == null) {
                return null;
            }
            if (Boolean.TRUE.equals(fee.free())) {
                return 0;
            }
            if (fee.basicFee() == null || fee.basicFee() < 0) {
                return null;
            }
            int stay = Math.max(0, stayMinutes);
            int basicMin = fee.basicMinutes() != null && fee.basicMinutes() > 0 ? fee.basicMinutes() : 0;
            long total = fee.basicFee();
            int extra = Math.max(0, stay - basicMin);
            boolean hasUnit = fee.unitMinutes() != null && fee.unitMinutes() > 0 && fee.unitFee() != null && fee.unitFee() > 0;
            // 추가 요금 칸이 비어 있으면 기본 시간·요금이 계속 반복된다고 본다 (기본 요금만 받는 것으로 낮게 잡지 않게)
            int unitMin = hasUnit ? fee.unitMinutes() : basicMin;
            int unitFee = hasUnit ? fee.unitFee() : fee.basicFee();
            if (extra > 0 && unitMin > 0 && unitFee > 0) {
                long units = (extra + unitMin - 1L) / unitMin;
                total += units * unitFee;
            }
            if (fee.dayFee() != null && fee.dayFee() > 0) {
                total = Math.min(total, fee.dayFee());
            }
            return (int) Math.min(Integer.MAX_VALUE, Math.max(0, total));
        }

        public Integer estimate(int stayMinutes) {
            return estimate(this, stayMinutes);
        }
    }

    /** 주변 주차장 한 곳 */
    public record ParkingLot(String name, String addr, Integer distance, double lat, double lng, String placeUrl,
            ParkingFee fee, Integer estimatedFee) {

        public ParkingLot withEstimatedFee(Integer estimated) {
            return new ParkingLot(name, addr, distance, lat, lng, placeUrl, fee, estimated);
        }
    }

    /** GET /api/parking/near 응답 */
    public record ParkingResponse(boolean live, List<ParkingLot> items) {
    }
}
