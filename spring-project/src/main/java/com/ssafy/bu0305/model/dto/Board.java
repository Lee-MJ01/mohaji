package com.ssafy.bu0305.model.dto;

import java.time.LocalDateTime;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.ssafy.bu0305.auth.OwnerIdSerializer;

import lombok.Data;
import tools.jackson.databind.annotation.JsonSerialize;

/** 공유게시판 글 (F110) */
@Data
public class Board {
    private Integer boardId;
    @JsonSerialize(using = OwnerIdSerializer.class)
    private String userId;
    private String userName;

    @NotBlank(message = "제목을 입력해 주세요.")
    @Size(max = 100, message = "제목은 100자까지예요.")
    private String title;

    @NotBlank(message = "내용을 입력해 주세요.")
    @Size(max = 5000, message = "내용은 5000자까지예요.")
    private String content;

    /** 장소 후기 별점 1~5 (장소 태그가 있는 글에서만 의미, 안 남기면 null) */
    private Integer rating;
    /** 쓰기·수정 요청 : 태그할 관광지 번호 (최대 5, 수정 때 null 이면 태그를 그대로 둔다) */
    private List<Integer> attractionNos;
    /** 상세 응답 : 태그된 장소 */
    private List<BoardPlace> places;
    /** 목록 응답 : 태그된 장소 수 */
    private int placeCount;

    private int hit;
    /** 참여 조회수 (10초 이상 읽음) */
    private int engagedHit;
    private int commentCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
