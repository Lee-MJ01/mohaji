package com.ssafy.bu0305.model.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.ssafy.bu0305.auth.OwnerIdSerializer;

import lombok.Data;
import tools.jackson.databind.annotation.JsonSerialize;

/** 회원 핫플레이스 (F105) : 사진 + 위치 + 다녀온 날 + 유형 + 설명 */
@Data
public class Hotplace {
    private Integer hotplaceId;
    @JsonSerialize(using = OwnerIdSerializer.class)
    private String userId;
    private String userName;
    private String title;
    private Integer contentTypeId;
    private String contentTypeName;
    private LocalDate visitDate;
    private String description;
    private String imagePath;
    @JsonIgnore
    private String originalName;
    private Double latitude;
    private Double longitude;
    private String address;
    private Integer sidoCode;
    private String sidoName;
    private int likeCount;
    /** 공개 조회수 / 참여 조회수 */
    private int hit;
    private int engagedHit;
    /** 로그인 회원이 좋아요를 눌렀는지 (비로그인이면 false) */
    private boolean liked;
    private LocalDateTime createdAt;

    /** 근처 조회 시 기준 지점까지의 직선거리(km) */
    private Double distanceKm;
}
