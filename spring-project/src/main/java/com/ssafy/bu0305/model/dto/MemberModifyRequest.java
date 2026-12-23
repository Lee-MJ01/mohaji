package com.ssafy.bu0305.model.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** 내 정보 수정 요청 전용 : 회원 정보에 현재 비밀번호(이메일이나 비밀번호를 바꿀 때 필요)를 더한 것. 응답에는 쓰지 않는다. */
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true, exclude = "currentPw")
public class MemberModifyRequest extends Member {

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String currentPw;
}
