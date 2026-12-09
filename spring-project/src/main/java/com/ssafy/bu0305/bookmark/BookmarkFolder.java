package com.ssafy.bu0305.bookmark;

import java.time.LocalDateTime;

import lombok.Data;

/** 개인 찜 폴더 (F7) */
@Data
public class BookmarkFolder {
    private Integer folderId;
    private String userId;
    private String name;
    private boolean isDefault;
    private int itemCount;
    private LocalDateTime createdAt;
}
