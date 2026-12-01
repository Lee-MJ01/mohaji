package com.ssafy.bu0305.room.dto;

import java.time.LocalDate;

import lombok.Data;

/** 멤버 한 명이 갈 수 있다고 한 날 하루 (스냅샷 조립용) */
@Data
public class RoomAvailability {
    private String userId;
    private LocalDate day;
}
