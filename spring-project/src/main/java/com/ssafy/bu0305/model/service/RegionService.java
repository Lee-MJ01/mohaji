package com.ssafy.bu0305.model.service;

import java.util.List;

import com.ssafy.bu0305.model.dto.ContentType;
import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.dto.Sido;

/** 시도 / 구군 / 콘텐츠 유형 코드 조회 */
public interface RegionService {

    List<Sido> getSidos();

    List<Gugun> getGuguns(int sidoCode);

    /** 전국 구군 (이름만으로 지역을 찾을 때) */
    List<Gugun> getAllGuguns();

    List<ContentType> getContentTypes();
}
