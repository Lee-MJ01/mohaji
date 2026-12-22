package com.ssafy.bu0305.model.dto;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.ssafy.bu0305.auth.OwnerIdSerializer;

import lombok.Data;
import tools.jackson.databind.annotation.JsonSerialize;

/** 공지사항 (F109) — pinned 도 래퍼 Boolean 으로 둔다 (JSON 키가 pinned 로 나오도록) */
@Data
public class Notice {
    private Integer noticeId;
    @JsonSerialize(using = OwnerIdSerializer.class)
    private String userId;
    private String userName;

    @NotBlank(message = "제목을 입력해 주세요.")
    @Size(max = 100, message = "제목은 100자까지예요.")
    private String title;

    @NotBlank(message = "내용을 입력해 주세요.")
    @Size(max = 5000, message = "내용은 5000자까지예요.")
    private String content;

    private Boolean pinned = false;
    private int hit;
    /** 참여 조회수 (10초 이상 읽음) */
    private int engagedHit;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
