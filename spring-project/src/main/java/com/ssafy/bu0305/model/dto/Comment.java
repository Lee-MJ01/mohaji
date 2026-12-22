package com.ssafy.bu0305.model.dto;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.ssafy.bu0305.auth.OwnerIdSerializer;

import lombok.Data;
import tools.jackson.databind.annotation.JsonSerialize;

/** 게시판 댓글 */
@Data
public class Comment {
    private Integer commentId;
    private Integer boardId;
    @JsonSerialize(using = OwnerIdSerializer.class)
    private String userId;
    private String userName;

    @NotBlank(message = "댓글을 입력해 주세요.")
    @Size(max = 500, message = "댓글은 500자까지예요.")
    private String content;

    private LocalDateTime createdAt;
}
