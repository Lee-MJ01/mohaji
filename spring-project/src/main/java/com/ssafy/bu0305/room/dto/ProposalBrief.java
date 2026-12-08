package com.ssafy.bu0305.room.dto;

/** AI 방 브리핑용 계획안 요약 */
public record ProposalBrief(int proposalId, String title, int dayCount, int votes) {
}
