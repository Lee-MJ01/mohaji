package com.ssafy.bu0305.room.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 여행방 지출 1건에 대한 멤버별 몫 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RoomExpenseShare {
    private Integer expenseId;
    private String userId;
    private String userName;
    private int shareAmount;
}
