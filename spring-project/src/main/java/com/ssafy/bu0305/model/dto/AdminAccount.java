package com.ssafy.bu0305.model.dto;

import java.time.LocalDateTime;

import lombok.Data;

/** 관리자 계정 목록의 한 줄. createdBy 는 admin_logs(ACCOUNT_CREATE)에서 찾으며, SQL 로 만든 초기 계정은 null */
@Data
public class AdminAccount {
    private String userId;
    private String userName;
    private String email;
    private LocalDateTime joinDate;
    private String createdBy;
}
