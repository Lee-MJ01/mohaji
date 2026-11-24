package com.ssafy.bu0305.model.dto;

import java.time.LocalDate;

import lombok.Data;

/** 핫플 등록·수정 폼 (multipart 의 텍스트 필드). 사진은 별도 파트로 받는다 */
@Data
public class HotplaceForm {
    private String title;
    private Integer contentTypeId;
    private LocalDate visitDate;
    private String description;
    private Double latitude;
    private Double longitude;
    private String address;
}
