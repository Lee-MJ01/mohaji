package com.ssafy.bu0305.model.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.bu0305.model.dto.PlanTransit;

@Mapper
public interface PlanTransitMapper {

    /** toRegionId 로 도착 블록을 가리킨다 (서비스가 regionIdx 로 바꿔 돌려준다) */
    List<PlanTransit> selectByPlan(int planId);

    int insertBatch(@Param("planId") int planId, @Param("transits") List<PlanTransit> transits);

    int deleteByPlan(int planId);
}
