package com.ssafy.bu0305.model.service;

import java.time.Duration;
import java.util.List;

import org.springframework.stereotype.Service;

import com.ssafy.bu0305.config.EnjoyTripProperties;
import com.ssafy.bu0305.config.RouteProperties;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.exception.ExternalApiException;
import com.ssafy.bu0305.external.KakaoLocalClient;
import com.ssafy.bu0305.external.KakaoLocalClient.NearPlace;
import com.ssafy.bu0305.model.dto.ParkingDtos.ParkingFee;
import com.ssafy.bu0305.model.dto.ParkingDtos.ParkingLot;
import com.ssafy.bu0305.model.dto.ParkingDtos.ParkingResponse;
import com.ssafy.bu0305.util.GeoUtil;
import com.ssafy.bu0305.util.TtlCache;

import lombok.RequiredArgsConstructor;

/**
 * 카카오 로컬 PK6(주차장) 반경 500m 최대 5곳 + 공공데이터 전국주차장정보표준데이터 메모리 색인 요금 매칭.
 * - 카카오 주차장 목록은 좌표(소수 4자리) 기준 30분 캐시
 * - 요금은 {@link ParkingFeeIndex} 메모리 색인에서 즉시 매칭하고 체류 시간별 예상 요금을 계산
 * - 외부 API 실패나 색인 로딩 중에는 편집기를 막지 않고 안전하게 내려 준다
 */
@Service
@RequiredArgsConstructor
public class ParkingServiceImpl implements ParkingService {

    static final String PARKING_CODE = "PK6";
    static final int RADIUS_METERS = 500;
    static final int MAX_LOTS = 5;
    static final int MAX_STAY_MINUTES = 1440;

    private final KakaoLocalClient kakao;
    private final ParkingFeeIndex feeIndex;
    private final RouteProperties routeProps;
    private final EnjoyTripProperties enjoyProps;

    /** 좌표(소수 4자리)별 카카오 주변 주차장 목록 (30분 캐시) */
    private final TtlCache<String, List<NearPlace>> nearCache = new TtlCache<>(Duration.ofMinutes(30), 1000);

    @Override
    public ParkingResponse near(double lat, double lng, int stayMinutes) {
        if (outside(lat, lng)) {
            throw ApiException.badRequest("위치 좌표를 확인해 주세요 (국내만).");
        }
        if (stayMinutes < 0 || stayMinutes > MAX_STAY_MINUTES) {
            throw ApiException.badRequest("체류 시간은 0~1440분 사이로 입력해 주세요.");
        }
        if (!routeProps.live()) {
            return new ParkingResponse(false, List.of());
        }
        double roundedLat = GeoUtil.round(lat, 10_000);
        double roundedLng = GeoUtil.round(lng, 10_000);
        String coordKey = roundedLat + "," + roundedLng;
        List<NearPlace> places;
        try {
            places = nearCache.get(coordKey,
                    () -> kakao.categorySearch(PARKING_CODE, roundedLat, roundedLng, RADIUS_METERS, MAX_LOTS, routeProps.kakaoKey()));
        } catch (ExternalApiException e) {
            return new ParkingResponse(false, List.of());
        }
        String dataKey = dataGoKrKey();
        List<ParkingLot> priced = places.stream()
                .limit(MAX_LOTS)
                .map(p -> {
                    ParkingFee fee = dataKey == null ? null : feeIndex.find(p, dataKey);
                    int distance = GeoUtil.meters(lat, lng, p.lat(), p.lng());
                    return new ParkingLot(p.name(), p.addr(), distance, p.lat(), p.lng(), p.placeUrl(),
                            fee, ParkingFee.estimate(fee, stayMinutes));
                })
                .toList();
        return new ParkingResponse(true, priced);
    }

    private String dataGoKrKey() {
        if (enjoyProps == null || enjoyProps.api() == null) {
            return null;
        }
        String k = enjoyProps.api().dataGoKrKey();
        return k == null || k.isBlank() ? null : k;
    }

    private static boolean outside(double lat, double lng) {
        return !Double.isFinite(lat) || !Double.isFinite(lng) || lat < 32 || lat > 39.5 || lng < 124 || lng > 132;
    }
}
