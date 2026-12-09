package com.ssafy.bu0305.bookmark;

/** 개인 찜 담기 요청 (관광지 · 핫플 · 카카오 장소) */
public record BookmarkRequest(
        Integer folderId,
        String targetType,
        Integer attractionNo,
        Integer hotplaceId,
        String kakaoPlaceId,
        String placeName,
        String placeAddr,
        Double placeLat,
        Double placeLng,
        Integer placeSido,
        Integer placeGugun,
        String placeKind,
        String memo) {
}
