package com.ssafy.bu0305.room.dto;

import java.util.List;

/** 여행방 지출 목록과 N분의 1 정산 요약 (F2) */
public record RoomExpenseSummary(
        long totalAmount,
        int count,
        long perPersonAvg,
        Integer budgetPerPerson,
        List<RoomExpense> expenses,
        List<MemberBalance> balances,
        List<SettlementTransfer> transfers) {

    /** 멤버별 낸 돈 · 내 몫 · 차액(+면 받을 돈, -면 보낼 돈) */
    public record MemberBalance(String userId, String userName, long paid, long share, long balance) {
    }

    /** 최소 송금 정산 결과: from → to 로 amount 원 */
    public record SettlementTransfer(
            String fromUserId,
            String fromUserName,
            String toUserId,
            String toUserName,
            long amount) {
    }
}
