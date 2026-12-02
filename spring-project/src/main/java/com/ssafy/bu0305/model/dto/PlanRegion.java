package com.ssafy.bu0305.model.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;

import lombok.Data;

/** 여행 계획의 지역 블록 : Day 안에서 같은 지역(시 또는 시·군) 장소를 묶는다 */
@Data
public class PlanRegion {
    private Integer regionId;
    /** 안정 ID (UUID) — 저장해도 바뀌지 않는다. 공동 편집 op 가 이 값으로 블록을 가리킨다. 없으면 서버가 만든다 */
    private String uid;
    @JsonIgnore
    private Integer planId;
    private int dayNo;
    /** Day 안 블록 순서 (서버가 1부터 다시 매긴다) */
    private int seq;
    private int sidoCode;
    /** 시 단위 지역(시도코드 1~8)이면 null */
    private Integer gugunCode;
    /** 이동 수단, null = 계획 기본값 상속 */
    private String mode;

    /** 화면 표시 이름 (조회 시 조인 또는 장소에서 채움) */
    private String name;

    public RegionKey key() {
        return RegionKey.of(sidoCode, gugunCode);
    }
}
