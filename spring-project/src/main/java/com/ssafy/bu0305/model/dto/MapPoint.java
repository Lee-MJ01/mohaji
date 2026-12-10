package com.ssafy.bu0305.model.dto;

import lombok.Data;

/** 지도 점 하나 : 지도에 작게 찍을 관광지 (목록 카드보다 가벼운 정보만) */
@Data
public class MapPoint {
    private int no;
    private String title;
    private Double lat;
    private Double lng;
    private Integer contentTypeId;
    private String image;
}
