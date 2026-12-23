package com.ssafy.bu0305.model.dto;

import lombok.Data;

/** 핫플 목록 조건 : 유형·지역 필터, 정렬(latest | popular) */
@Data
public class HotplaceSearch {
    private Integer contentTypeId;
    private Integer sidoCode;
    private String sort = "latest";
    private Boolean mine;
    private int page = 1;
    private int size = 12;

    /** 서비스가 채운다 : 좋아요 여부 계산용 (요청 파라미터로 받지 않는다) */
    private String loginUserId;
    /** 서비스가 채운다 : 내 핫플 필터용 (요청 파라미터로 받지 않는다) */
    private String authorUserId;

    public long getOffset() {
        return (Math.max(page, 1) - 1L) * size;
    }
}
