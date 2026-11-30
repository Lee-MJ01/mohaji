package com.ssafy.bu0305.ai.resource.dto;

import com.ssafy.bu0305.model.dto.Hotplace;

/** 회원 핫플레이스 한 곳 (좋아요 순 조회용) */
public record HotplaceInfo(int hotplaceId, String title, String type, String sido, String address,
        String description, int likeCount, Double lat, Double lng) {

    private static final int DESC_MAX = 80;

    public static HotplaceInfo from(Hotplace h) {
        String d = h.getDescription();
        if (d != null && d.length() > DESC_MAX) {
            d = d.substring(0, DESC_MAX) + "…";
        }
        return new HotplaceInfo(h.getHotplaceId() == null ? 0 : h.getHotplaceId(), h.getTitle(),
                h.getContentTypeName(), h.getSidoName(), h.getAddress(), d, h.getLikeCount(), h.getLatitude(),
                h.getLongitude());
    }
}
