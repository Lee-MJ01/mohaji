package com.ssafy.bu0305.model.dto;

/**
 * 충전소 한 곳(충전기 묶음).
 * state : ok(대기 가능) | use(모두 충전중) | off(점검·중지). fast : 급속 충전기가 있는지
 */
public record EvStation(String statId, String statNm, String addr, double lat, double lng, String useTime,
        String busiNm, int total, int available, int charging, int broken, boolean fast, double distanceKm,
        String state) {

    public EvStation withDistance(double km) {
        return new EvStation(statId, statNm, addr, lat, lng, useTime, busiNm, total, available, charging, broken, fast,
                km, state);
    }
}
