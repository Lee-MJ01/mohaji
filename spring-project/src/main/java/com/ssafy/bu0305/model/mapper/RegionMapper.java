package com.ssafy.bu0305.model.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.bu0305.model.dto.ContentType;
import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.dto.Sido;

@Mapper
public interface RegionMapper {

    List<Sido> selectSidos();

    List<Gugun> selectGuguns(int sidoCode);

    List<Gugun> selectAllGuguns();

    List<ContentType> selectContentTypes();

    /** 시도 이름 (없으면 null) */
    String selectSidoName(int sidoCode);

    /** 그 시도에서 좌표와 가장 가까운 관광지의 구군 코드 — 주소 이름으로 구군을 못 맞출 때 (없으면 null) */
    Integer selectNearestGugun(@Param("sidoCode") int sidoCode, @Param("lat") double lat, @Param("lng") double lng);
}
