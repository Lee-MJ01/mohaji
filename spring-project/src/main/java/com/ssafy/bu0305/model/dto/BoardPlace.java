package com.ssafy.bu0305.model.dto;

import lombok.Data;

/** 게시글에 태그된 장소 (글 상세 응답용) */
@Data
public class BoardPlace {
    private int no;
    private String title;
    private String image;
}
