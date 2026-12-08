package com.ssafy.bu0305.model.service;

import com.ssafy.bu0305.model.dto.PlaceDtos.PlaceResult;
import com.ssafy.bu0305.model.dto.PlaceDtos.PlaceSearchResponse;

/** 직접 고른 위치 : 카카오 장소 검색 · 지도 찍기(좌표 → 주소·지역 코드) */
public interface PlaceService {

    boolean available();

    /** q 1~50자. lat·lng 를 주면 거리도, rect 를 주면 그 지도 범위 안만 */
    PlaceSearchResponse search(String q, Double lat, Double lng, String rect);

    /** 지도에서 찍은 좌표 → 이름(건물·주소)·주소·지역 코드. 국내가 아니거나 주소가 없는 곳(바다)이면 400 */
    PlaceResult reverse(double lat, double lng);
}
