package com.ssafy.bu0305.util;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;

import org.springframework.core.io.ClassPathResource;

/** 좌표 근처의 충전소 API 시군구 코드(zscode)를 가까운 순으로 찾는다 (resources/data/ev-districts.csv) */
public final class EvDistricts {

    private static final List<Box> BOXES = load();

    private EvDistricts() {
    }

    /** km : 좌표에서 시군구 범위까지의 최소 거리 (범위 안이면 0) */
    public record Near(String zscode, double km) {
    }

    private record Box(String zscode, double minLat, double minLng, double maxLat, double maxLng) {
        double km(double lat, double lng) {
            return GeoUtil.km(lat, lng, Math.clamp(lat, minLat, maxLat), Math.clamp(lng, minLng, maxLng));
        }
    }

    public static List<Near> within(double lat, double lng, double radiusKm) {
        return BOXES.stream().map(b -> new Near(b.zscode(), b.km(lat, lng))).filter(n -> n.km() <= radiusKm)
                .sorted(Comparator.comparingDouble(Near::km)).toList();
    }

    private static List<Box> load() {
        try {
            return new ClassPathResource("data/ev-districts.csv").getContentAsString(StandardCharsets.UTF_8).lines()
                    .filter(l -> !l.isBlank() && !l.startsWith("#")).map(l -> l.split(","))
                    .map(c -> new Box(c[0], Double.parseDouble(c[1]), Double.parseDouble(c[2]),
                            Double.parseDouble(c[3]), Double.parseDouble(c[4])))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
