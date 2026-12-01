package com.ssafy.bu0305.room.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonIgnore;

import lombok.Data;

/** 여행방 */
@Data
public class TripRoom {
    private String roomId;
    private String ownerId;
    private String title;
    /** 응답에는 스냅샷의 별도 필드로만 내보낸다 */
    @JsonIgnore
    private String inviteToken;
    private String status;
    private LocalDate dateWindowStart;
    private LocalDate dateWindowEnd;
    private LocalDate tripStart;
    private LocalDate tripEnd;
    private Integer budgetPerPerson;
    private Integer confirmedProposalId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime activityAt;
}
