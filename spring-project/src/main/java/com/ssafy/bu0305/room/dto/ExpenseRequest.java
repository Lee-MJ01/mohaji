package com.ssafy.bu0305.room.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** 여행방 지출 등록·수정 요청 (shares 가 있으면 직접 분배, 없으면 participantIds 로 N분의 1) */
public record ExpenseRequest(
        String payerId,
        String title,
        String category,
        Integer amount,
        LocalDate spentDate,
        String memo,
        List<String> participantIds,
        Map<String, Integer> shares,
        String receiptPath) {
}
