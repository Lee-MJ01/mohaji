package com.ssafy.bu0305.model.service;

import com.ssafy.bu0305.model.dto.EvChargerResponse;

/** 전기차 충전소 (F114) : 좌표 반경의 충전소와 충전 상태 */
public interface EvChargerService {

    EvChargerResponse stations(double lat, double lng, double radiusKm);
}
