package com.ssafy.bu0305.bookmark;

import java.time.LocalDateTime;

import lombok.Data;

/** 개인 찜 장소 1건 — 관광지·핫플·카카오 장소 공통 표현 (F7·D8) */
@Data
public class BookmarkItem {
    private Integer bookmarkId;
    private Integer folderId;
    private String folderName;
    private String userId;
    private String targetType;
    private Integer attractionNo;
    private Integer hotplaceId;
    private String kakaoPlaceId;
    private String title;
    private String addr;
    private String image;
    private Double lat;
    private Double lng;
    private Integer sidoCode;
    private Integer gugunCode;
    private Integer contentTypeId;
    private String placeKind;
    private String memo;
    private LocalDateTime createdAt;
}
