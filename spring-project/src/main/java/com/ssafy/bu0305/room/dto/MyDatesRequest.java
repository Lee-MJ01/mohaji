package com.ssafy.bu0305.room.dto;

import java.time.LocalDate;
import java.util.List;

/** 내가 갈 수 있는 날 (전체 교체) */
public record MyDatesRequest(List<LocalDate> days) {
}
