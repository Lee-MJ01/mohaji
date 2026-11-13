package com.ssafy.bu0305.model.dto;

import lombok.Data;

@Data
public class Sido {
    private int sidoCode;
    private String sidoName;

    /** 이 시도에 등록된 관광지 수 (메인 지역 타일) */
    private int attractionCount;
}
