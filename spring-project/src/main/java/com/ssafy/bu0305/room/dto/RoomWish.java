package com.ssafy.bu0305.room.dto;

import java.time.LocalDateTime;

import lombok.Data;

/** 여행방 찜 (관광지 정보·좋아요 수는 JOIN, 카카오 장소는 place_* 컬럼 사용) */
@Data
public class RoomWish {
    private Integer wishId;
    private String roomId;
    private Integer attractionNo;
    private Integer contentId;
    private String kakaoPlaceId;
    private String title;
    private String addr1;
    private String firstImage1;
    private Double latitude;
    private Double longitude;
    private Integer placeSido;
    private Integer placeGugun;
    private String placeKind;
    private String addedBy;
    private String addedByName;
    private String memo;
    private int likeCount;
    private boolean likedByMe;
    private LocalDateTime createdAt;
}
