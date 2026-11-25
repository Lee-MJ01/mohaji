package com.ssafy.bu0305.ai.resource.dto;

import java.util.List;

import com.ssafy.bu0305.model.dto.Hotplace;

/** 기준 관광지 근처의 관광지와 회원 핫플 */
public record NearbyPlaces(List<AttractionInfo> attractions, List<HotplaceBrief> hotplaces) {

    public record HotplaceBrief(String title, String type, String address, Double distanceKm, int likeCount) {

        public static HotplaceBrief from(Hotplace h) {
            return new HotplaceBrief(h.getTitle(), h.getContentTypeName(), h.getAddress(), h.getDistanceKm(),
                    h.getLikeCount());
        }
    }
}
