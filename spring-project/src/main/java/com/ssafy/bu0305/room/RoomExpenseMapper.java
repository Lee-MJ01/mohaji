package com.ssafy.bu0305.room;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.bu0305.room.dto.RoomExpense;
import com.ssafy.bu0305.room.dto.RoomExpenseShare;

/** 여행방 지출 기록 매퍼 (F2) */
@Mapper
public interface RoomExpenseMapper {

    List<RoomExpense> listExpenses(@Param("roomId") String roomId);

    List<RoomExpenseShare> listSharesByRoom(@Param("roomId") String roomId);

    List<RoomExpenseShare> listSharesByExpense(@Param("expenseId") int expenseId);

    RoomExpense findExpense(@Param("expenseId") int expenseId);

    int countExpenses(@Param("roomId") String roomId);

    boolean hasReceiptInRoom(@Param("roomId") String roomId, @Param("path") String path);

    boolean hasReceipt(@Param("path") String path);

    List<String> listReceiptPaths(@Param("roomId") String roomId);

    int insertExpense(RoomExpense expense);

    int updateExpense(RoomExpense expense);

    int deleteExpense(@Param("expenseId") int expenseId);

    int insertShares(@Param("expenseId") int expenseId, @Param("shares") List<RoomExpenseShare> shares);

    int deleteShares(@Param("expenseId") int expenseId);
}
