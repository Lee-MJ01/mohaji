package com.ssafy.bu0305.friend;

import java.time.LocalDateTime;

import lombok.Data;

/** friendships 한 줄 + (목록 조회일 때) 상대 이름 */
@Data
public class Friendship {
    private String userLo;
    private String userHi;
    private String requesterId;
    /** PENDING | ACCEPTED */
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime acceptedAt;

    /** 목록 조회에서만 : 나 말고 상대 */
    private String otherId;
    private String otherName;

    public boolean isAccepted() {
        return "ACCEPTED".equals(status);
    }
}
