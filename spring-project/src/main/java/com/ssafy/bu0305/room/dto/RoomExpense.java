package com.ssafy.bu0305.room.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import lombok.Data;

/** 여행방 지출 기록 1건 (F2) */
@Data
public class RoomExpense {
    private Integer expenseId;
    private String roomId;
    private String payerId;
    private String payerName;
    private String title;
    private String category;
    private int amount;
    private LocalDate spentDate;
    private String memo;
    /** 영수증 사진 웹 경로 (/uploads/receipts/...) */
    private String receiptPath;
    private String createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<RoomExpenseShare> shares = new ArrayList<>();
}
