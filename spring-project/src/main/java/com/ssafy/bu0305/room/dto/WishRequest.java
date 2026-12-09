package com.ssafy.bu0305.room.dto;

/** 찜 담기 요청 (관광지 attractionNo 또는 카카오 장소 kakaoPlaceId + placeName) */
public record WishRequest(
        Integer attractionNo,
        String memo,
        String kakaoPlaceId,
        String placeName,
        String placeAddr,
        Double placeLat,
        Double placeLng,
        Integer placeSido,
        Integer placeGugun,
        String placeKind) {

    public WishRequest(Integer attractionNo, String memo) {
        this(attractionNo, memo, null, null, null, null, null, null, null, null);
    }
}
