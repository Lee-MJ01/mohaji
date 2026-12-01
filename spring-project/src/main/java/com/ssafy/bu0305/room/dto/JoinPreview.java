package com.ssafy.bu0305.room.dto;

/** 초대 링크 미리보기. roomId는 이미 멤버일 때만 채운다 */
public record JoinPreview(String title, String ownerName, int memberCount, boolean full, boolean alreadyMember,
        String roomId) {
}
