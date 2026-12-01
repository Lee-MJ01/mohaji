package com.ssafy.bu0305.room.dto;

/** 할 일 만들기·고치기 요청. 고칠 때는 값이 있는 것만 바꾸고, 담당자를 비우려면 clearAssignee=true */
public record TaskRequest(String title, String assigneeId, Boolean clearAssignee, Boolean done) {
}
