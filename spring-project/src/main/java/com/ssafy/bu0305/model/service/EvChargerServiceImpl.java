package com.ssafy.bu0305.model.service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.ssafy.bu0305.config.EnjoyTripProperties;
import com.ssafy.bu0305.external.EvChargerClient;
import com.ssafy.bu0305.model.dto.EvChargerResponse;
import com.ssafy.bu0305.model.dto.EvStation;
import com.ssafy.bu0305.model.dto.RawCharger;
import com.ssafy.bu0305.model.mapper.HotplaceMapper;
import com.ssafy.bu0305.util.GeoUtil;
import com.ssafy.bu0305.util.SidoZcode;
import com.ssafy.bu0305.util.TtlCache;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class EvChargerServiceImpl implements EvChargerService {

    private static final int MAX_STATIONS = 50;

    private final EvChargerClient client;
    private final EnjoyTripProperties props;
    private final HotplaceMapper hotplaceMapper; // 좌표 → 시도 추정(nearestSido) 재사용

    /** 시도별 충전기 원본 5분 캐시 (상태가 자주 바뀌므로 짧게) */
    private final TtlCache<String, List<RawCharger>> cache = new TtlCache<>(Duration.ofMinutes(5), 40);

    @Override
    public EvChargerResponse stations(double lat, double lng, double radiusKm) {
        double radius = Math.min(Math.max(radiusKm, 1), 20);
        String key = props.api().dataGoKrKey();
        boolean mock = props.api().mock() || key == null || key.isBlank();

        List<RawCharger> raw;
        if (mock) {
            raw = cache.get("sample", client::loadSample);
        } else {
            String zcode = SidoZcode.of(hotplaceMapper.nearestSido(lat, lng));
            raw = zcode == null ? List.of() : cache.get(zcode, () -> client.fetch(zcode, key));
        }
        return new EvChargerResponse(mock, group(raw, lat, lng, radius));
    }

    /** 반경 필터 → statId 로 묶기 → 거리순 최대 50곳 (순수 함수, 테스트 대상) */
    static List<EvStation> group(List<RawCharger> raw, double lat, double lng, double radiusKm) {
        Map<String, List<RawCharger>> byStat = new LinkedHashMap<>();
        for (RawCharger c : raw) {
            if (c.statId() == null || c.lat() == null || c.lng() == null) {
                continue;
            }
            byStat.computeIfAbsent(c.statId(), k -> new ArrayList<>()).add(c);
        }
        List<EvStation> out = new ArrayList<>();
        for (List<RawCharger> list : byStat.values()) {
            RawCharger f = list.get(0);
            double sLat;
            double sLng;
            try {
                sLat = Double.parseDouble(f.lat());
                sLng = Double.parseDouble(f.lng());
            } catch (NumberFormatException e) {
                continue;
            }
            double km = GeoUtil.km(lat, lng, sLat, sLng);
            if (km > radiusKm) {
                continue;
            }
            int available = (int) list.stream().filter(c -> "2".equals(c.stat())).count();
            int charging = (int) list.stream().filter(c -> "3".equals(c.stat())).count();
            int broken = (int) list.stream().filter(c -> "1".equals(c.stat()) || "4".equals(c.stat()) || "5".equals(c.stat())).count();
            boolean fast = list.stream().anyMatch(c -> c.chgerType() != null && !"02".equals(c.chgerType()));
            String state = available > 0 ? "ok" : charging > 0 ? "use" : "off";
            out.add(new EvStation(f.statId(), f.statNm(), f.addr(), sLat, sLng, f.useTime(), f.busiNm(), list.size(),
                    available, charging, broken, fast, Math.round(km * 10) / 10.0, state));
        }
        out.sort(Comparator.comparingDouble(EvStation::distanceKm));
        return out.size() > MAX_STATIONS ? new ArrayList<>(out.subList(0, MAX_STATIONS)) : out;
    }
}
