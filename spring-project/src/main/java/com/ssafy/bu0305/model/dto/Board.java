package com.ssafy.bu0305.model.dto;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 공유게시판 글 (F110) */
@Data
public class Board {
    private Integer boardId;
    private String userId;
    private String userName;

    @NotBlank(message = "제목을 입력해 주세요.")
    @Size(max = 100, message = "제목은 100자까지예요.")
    private String title;

    @NotBlank(message = "내용을 입력해 주세요.")
    @Size(max = 5000, message = "내용은 5000자까지예요.")
    private String content;

    private int hit;
    /** 참여 조회수 (10초 이상 읽음) */
    private int engagedHit;
    private int commentCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
