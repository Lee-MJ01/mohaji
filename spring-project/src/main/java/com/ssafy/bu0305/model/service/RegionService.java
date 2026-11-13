package com.ssafy.bu0305.model.service;

import java.util.List;

import com.ssafy.bu0305.model.dto.ContentType;
import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.dto.Sido;

/** 시도 / 구군 / 콘텐츠 유형 코드 조회 */
public interface RegionService {

    List<Sido> getSidos();

    List<Gugun> getGuguns(int sidoCode);

    List<ContentType> getContentTypes();
}
