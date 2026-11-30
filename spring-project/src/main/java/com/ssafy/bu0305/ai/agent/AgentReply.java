package com.ssafy.bu0305.ai.agent;

/** 에이전트 답변. draftId 는 이번 답변에서 일정 초안이 만들어졌을 때만 있다 */
public record AgentReply(String answer, String draftId) {
}
