package com.ssafy.bu0305.model.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.ssafy.bu0305.model.dto.PlanRegion;

@Mapper
public interface PlanRegionMapper {

    /** Day·순서대로, 이름(시 단위는 시도 이름, 시·군 단위는 구군 이름) 포함 */
    List<PlanRegion> selectByPlan(int planId);

    /** 한 건씩 넣어 regionId 를 받는다 (장소가 이 번호를 참조) */
    int insert(PlanRegion region);

    int deleteByPlan(int planId);
}
