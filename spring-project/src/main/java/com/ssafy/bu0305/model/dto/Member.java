package com.ssafy.bu0305.model.dto;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonIgnore;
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

    /** USER | ADMIN */
    private String role;

    // 조인 컬럼 (관심 지역 이름)
    private String sidoName;
    private String gugunName;

    /** 응답(JSON)에 admin 필드가 생기지 않도록 무시 */
    @JsonIgnore
    public boolean isAdmin() {
        return "ADMIN".equals(role);
    }
}
