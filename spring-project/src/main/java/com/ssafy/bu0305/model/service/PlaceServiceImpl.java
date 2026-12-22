package com.ssafy.bu0305.model.service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import com.ssafy.bu0305.config.RouteProperties;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.external.KakaoLocalClient;
import com.ssafy.bu0305.external.KakaoLocalClient.LocalAddress;
import com.ssafy.bu0305.external.KakaoLocalClient.LocalPlace;
import com.ssafy.bu0305.model.dto.CustomPlace;
import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.dto.PlaceDtos.PlaceResult;
import com.ssafy.bu0305.model.dto.PlaceDtos.PlaceSearchResponse;
import com.ssafy.bu0305.model.mapper.RegionMapper;
import com.ssafy.bu0305.util.GeoUtil;
import com.ssafy.bu0305.util.TtlCache;

import lombok.RequiredArgsConstructor;

/**
 * 카카오 주소의 앞 두 마디("경기", "수원시 팔달구")를 관광지와 같은 시도·구군 코드로 바꾼다.
 * 시도는 이름표(고정 코드), 구군은 guguns 이름. 구군을 못 맞추면 그 시도에서 가장 가까운 관광지의 구군 코드.
 * 시도를 못 맞추는 곳(국외 등)은 검색 결과에서 뺀다.
 */
@Service
@RequiredArgsConstructor
public class PlaceServiceImpl implements PlaceService {

    static final int MAX_QUERY = 50;
    static final int SIZE = 15;
    static final String NOT_LIVE = "지금은 이 검색을 쓸 수 없어요.";

    /** 카카오 주소 첫 마디(짧은 이름) → 시도 코드 (sidos 표와 같은 값) */
    static final Map<String, Integer> SIDO = Map.ofEntries(Map.entry("서울", 1), Map.entry("인천", 2), Map.entry("대전", 3),
            Map.entry("대구", 4), Map.entry("광주", 5), Map.entry("부산", 6), Map.entry("울산", 7), Map.entry("세종", 8),
            Map.entry("경기", 31), Map.entry("강원", 32), Map.entry("충북", 33), Map.entry("충남", 34), Map.entry("경북", 35),
            Map.entry("경남", 36), Map.entry("전북", 37), Map.entry("전남", 38), Map.entry("제주", 39));
    private static final String[][] LONG = { { "경상북", "경북" }, { "경상남", "경남" }, { "전라북", "전북" }, { "전라남", "전남" },
            { "충청북", "충북" }, { "충청남", "충남" } };

    private final KakaoLocalClient kakao;
    private final RouteProperties props;
    private final RegionMapper regionMapper;

    private final TtlCache<String, List<PlaceResult>> searchCache = new TtlCache<>(Duration.ofMinutes(10), 500);
    private final TtlCache<String, PlaceResult> reverseCache = new TtlCache<>(Duration.ofHours(6), 2000);
    private final Map<Integer, List<Gugun>> guguns = new ConcurrentHashMap<>();
    private final Map<Integer, String> sidoNames = new ConcurrentHashMap<>();

    @Override
    public boolean available() {
        return props.live();
    }

    @Override
    public PlaceSearchResponse search(String q, Double lat, Double lng, String rect) {
        String query = q == null ? "" : q.strip();
        if (query.isEmpty() || query.length() > MAX_QUERY) {
            throw ApiException.badRequest("검색어는 1~50자예요.");
        }
        boolean near = lat != null && lng != null;
        if (near && outside(lat, lng)) {
            throw ApiException.badRequest("검색 기준 위치를 확인해 주세요.");
        }
        String bounds = searchRect(rect);
        if (!available()) {
            return new PlaceSearchResponse(List.of(), false, NOT_LIVE);
        }
        // 지도 범위나 중심이 다른 검색은 서로 다른 결과를 쓴다
        int scale = bounds == null ? 100 : 100_000;
        Double centerLat = near ? GeoUtil.round(lat, scale) : null;
        Double centerLng = near ? GeoUtil.round(lng, scale) : null;
        String center = near ? centerLat + "," + centerLng : "";
        String key = query + "|" + center + "|" + (bounds == null ? "" : bounds);
        List<PlaceResult> list = searchCache.get(key, () -> {
            List<PlaceResult> out = new ArrayList<>();
            for (LocalPlace p : kakao.search(query, centerLat, centerLng, bounds, SIZE, props.kakaoKey())) {
                PlaceResult r = toResult(p.id(), p.name(), p.addr(), p.lat(), p.lng(), p.region1(), p.region2(), p.category(),
                        p.lodging(), null);
                if (r != null) {
                    out.add(r);
                }
            }
            return out;
        });
        List<PlaceResult> results = near
                ? list.stream().map(p -> forRequest(p, p.lat(), p.lng(), GeoUtil.meters(lat, lng, p.lat(), p.lng()))).toList()
                : list;
        return new PlaceSearchResponse(results, true, results.isEmpty() ? "검색 결과가 없어요." : null);
    }

    private static String searchRect(String rect) {
        if (rect == null || rect.isBlank()) {
            return null;
        }
        String[] parts = rect.split(",", -1);
        if (parts.length == 4) {
            try {
                double west = Double.parseDouble(parts[0]);
                double south = Double.parseDouble(parts[1]);
                double east = Double.parseDouble(parts[2]);
                double north = Double.parseDouble(parts[3]);
                if (west >= -180 && east <= 180 && west < east && south >= -90 && north <= 90 && south < north) {
                    return west + "," + south + "," + east + "," + north;
                }
            } catch (NumberFormatException ignored) {
                // 숫자가 아닌 값도 잘못된 지도 범위로 안내한다
            }
        }
        throw ApiException.badRequest("검색할 지도 범위를 확인해 주세요.");
    }

    @Override
    public PlaceResult reverse(double lat, double lng) {
        if (outside(lat, lng)) {
            throw ApiException.badRequest("이 위치는 넣을 수 없어요 (국내만).");
        }
        if (!available()) {
            throw ApiException.badRequest("지금은 지도에서 장소를 고를 수 없어요.");
        }
        double roundedLat = GeoUtil.round(lat, 100_000);
        double roundedLng = GeoUtil.round(lng, 100_000);
        String key = roundedLat + "," + roundedLng;
        PlaceResult r = reverseCache.get(key, () -> {
            LocalAddress a = kakao.reverse(roundedLat, roundedLng, props.kakaoKey());
            return a == null ? null : toResult(null, a.name(), a.addr(), roundedLat, roundedLng,
                    a.region1(), a.region2(), null, false, null);
        }, v -> v != null);
        if (r == null) {
            throw ApiException.badRequest("이 위치는 넣을 수 없어요 (주소가 없는 곳).");
        }
        return forRequest(r, lat, lng, null);
    }

    private static PlaceResult forRequest(PlaceResult r, double lat, double lng, Integer distance) {
        return new PlaceResult(r.kakaoId(), r.name(), r.addr(), lat, lng, r.sidoCode(), r.gugunCode(),
                r.sidoName(), r.gugunName(), r.category(), r.kind(), distance);
    }

    /** 지역을 못 맞추면 null (결과에서 뺀다) */
    PlaceResult toResult(String id, String name, String addr, double lat, double lng, String region1, String region2,
            String category, boolean lodging, Integer distance) {
        Integer sido = sidoCode(region1);
        if (sido == null || name == null) {
            return null;
        }
        Gugun g = gugun(sido, region2, lat, lng);
        String cut = name.length() > 100 ? name.substring(0, 100) : name;
        String addrCut = addr != null && addr.length() > 200 ? addr.substring(0, 200) : addr;
        return new PlaceResult(id, cut, addrCut, lat, lng, sido, g == null ? null : g.getGugunCode(), sidoName(sido),
                g == null ? null : g.getGugunName(), category, lodging ? CustomPlace.HOTEL : CustomPlace.PLACE, distance);
    }

    /** "서울특별시"·"서울" → 1, "경상북도"·"경북" → 35, "전북특별자치도" → 37 */
    static Integer sidoCode(String region1) {
        if (region1 == null || region1.isBlank()) {
            return null;
        }
        String n = region1.strip();
        for (String[] l : LONG) {
            if (n.startsWith(l[0])) {
                n = l[1];
            }
        }
        return n.length() < 2 ? null : SIDO.get(n.substring(0, 2));
    }

    /** "수원시 팔달구" → 수원시. 이름으로 못 찾으면 가장 가까운 관광지의 구군 */
    Gugun gugun(int sido, String region2, double lat, double lng) {
        List<Gugun> list = guguns.computeIfAbsent(sido, regionMapper::selectGuguns);
        if (region2 != null && !region2.isBlank()) {
            String first = region2.strip().split("\\s+")[0];
            for (Gugun g : list) {
                if (g.getGugunName().equals(first)) {
                    return g;
                }
            }
            for (Gugun g : list) {
                if (region2.strip().startsWith(g.getGugunName())) {
                    return g;
                }
            }
        }
        if (sido <= 8) {
            return null; // 시 단위 지역은 구군이 없어도 블록이 같다
        }
        Integer code = regionMapper.selectNearestGugun(sido, lat, lng);
        return code == null ? null : list.stream().filter(g -> g.getGugunCode() == code).findFirst().orElse(null);
    }

    private String sidoName(int sido) {
        return sidoNames.computeIfAbsent(sido, s -> {
            String n = regionMapper.selectSidoName(s);
            return n == null ? "" : n;
        });
    }

    private static boolean outside(double lat, double lng) {
        return !(lat >= 32 && lat <= 39.5 && lng >= 124 && lng <= 132);
    }
}
