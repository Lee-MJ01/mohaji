package com.ssafy.bu0305.ai.resource.dto;

import java.util.Comparator;
import java.util.List;

import com.ssafy.bu0305.model.dto.EvChargerResponse;
import com.ssafy.bu0305.model.dto.EvStation;

/** 전기차 충전소 요약 : 전체 수·사용 가능 수 + 가까운 5곳 */
public record ChargerSummary(int stationCount, int availableStations, List<Station> top) {

    public record Station(String name, String addr, double distanceKm, String state, boolean fast, int available,
            int total) {
    }

    public static ChargerSummary from(EvChargerResponse r) {
        List<EvStation> all = r.stations() == null ? List.of() : r.stations();
        int availableStations = (int) all.stream().filter(s -> s.available() > 0).count();
        List<Station> top = all.stream().sorted(Comparator.comparingDouble(EvStation::distanceKm)).limit(5)
                .map(s -> new Station(s.statNm(), s.addr(), s.distanceKm(), s.state(), s.fast(), s.available(),
                        s.total()))
                .toList();
        return new ChargerSummary(all.size(), availableStations, top);
    }
}
