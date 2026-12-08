package com.ssafy.bu0305.model.service;

import com.ssafy.bu0305.model.dto.ParkingDtos.ParkingResponse;

/** 주변 주차장(카카오 PK6) + 예상 주차비(공공데이터 전국주차장정보표준데이터) 조회 */
public interface ParkingService {

    /**
     * 좌표 주변 500m 이내 주차장 최대 5곳과 체류 시간(분) 기준 예상 주차비를 돌려준다.
     * 카카오 키가 없거나 외부 호출 실패 시 {@code live=false, items=[]}.
     */
    ParkingResponse near(double lat, double lng, int stayMinutes);
}
