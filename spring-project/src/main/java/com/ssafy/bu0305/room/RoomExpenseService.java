package com.ssafy.bu0305.room;

import com.ssafy.bu0305.room.dto.ExpenseRequest;
import com.ssafy.bu0305.room.dto.RoomExpense;
import com.ssafy.bu0305.room.dto.RoomExpenseSummary;

/** 여행방 지출 기록 및 N분의 1 정산 서비스 (F2) */
public interface RoomExpenseService {

    RoomExpenseSummary summary(String roomId, String userId);

    RoomExpense add(String roomId, String userId, ExpenseRequest request);

    RoomExpense update(String roomId, String userId, int expenseId, ExpenseRequest request);

    void remove(String roomId, String userId, int expenseId);
}
