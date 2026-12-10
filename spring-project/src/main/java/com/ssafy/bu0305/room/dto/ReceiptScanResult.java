package com.ssafy.bu0305.room.dto;

import java.time.LocalDate;
import java.util.List;

/** 영수증 올리기 결과: 저장된 사진 경로 + AI가 읽은 값 (못 읽었으면 aiRead=false, 나머지는 null) */
public record ReceiptScanResult(
        String receiptPath,
        boolean aiRead,
        String storeName,
        String title,
        Integer amount,
        LocalDate spentDate,
        String category,
        List<Item> items,
        String message) {

    public record Item(String name, Integer amount) {
    }
}
