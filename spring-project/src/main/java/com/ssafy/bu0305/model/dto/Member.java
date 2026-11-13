package com.ssafy.bu0305.model.dto;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/** 회원 */
@Data
public class Member {
    private String userId;
    private String userName;

    /** 요청으로만 받고 응답(JSON)에는 내보내지 않는다 */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String userPw;

    private String emailId;
    private String emailDomain;
    private Integer sidoCode;
    private Integer gugunCode;
    private LocalDateTime joinDate;

    // 조인 컬럼 (관심 지역 이름)
    private String sidoName;
    private String gugunName;
}
