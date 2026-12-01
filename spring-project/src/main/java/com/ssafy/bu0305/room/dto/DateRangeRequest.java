package com.ssafy.bu0305.room.dto;

import java.time.LocalDate;

/** 날짜 범위 요청 (날짜 후보 기간·여행 날짜). 여행 날짜 해제는 둘 다 null */
public record DateRangeRequest(LocalDate start, LocalDate end) {
}
