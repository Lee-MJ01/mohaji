package com.ssafy.bu0305.ai.receipt;

import java.time.LocalDate;
import java.util.List;

/** 영수증 사진에서 읽어 낸 값 (검증을 마친 상태, 못 읽은 칸은 null) */
public record ReceiptReading(String storeName, Integer amount, LocalDate spentDate, String category,
        List<Item> items) {

    /** 영수증 품목 한 줄 */
    public record Item(String name, Integer amount) {
    }
}
