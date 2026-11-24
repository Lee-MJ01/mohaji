package com.ssafy.bu0305.model.dto;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 계획 등록·수정 요청 : 계획 + 장소 전체를 한 번에 받는다 */
@Data
public class PlanRequest {

    @NotBlank(message = "제목을 입력해 주세요.")
    @Size(max = 100, message = "제목은 100자까지예요.")
    private String title;

    @NotNull(message = "출발일을 골라 주세요.")
    private LocalDate startDate;

    @NotNull(message = "도착일을 골라 주세요.")
    private LocalDate endDate;

    @PositiveOrZero(message = "예산은 0 이상이어야 해요.")
    private Integer budget;

    @Size(max = 1000, message = "메모는 1000자까지예요.")
    private String memo;

    private Boolean isPublic = false;

    @Valid
    @Size(max = 100, message = "장소는 100개까지 담을 수 있어요.")
    private List<PlanItem> items = new ArrayList<>();
}
