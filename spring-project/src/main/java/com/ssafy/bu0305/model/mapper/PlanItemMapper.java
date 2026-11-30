package com.ssafy.bu0305.model.mapper;

import java.util.Collection;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.PlanItem;

@Mapper
public interface PlanItemMapper {

    /** attractions + sidos + guguns 조인, Day·순서대로 */
    List<PlanItem> selectByPlan(int planId);

    int insertBatch(@Param("planId") int planId, @Param("items") List<PlanItem> items);

    int deleteByPlan(int planId);

    /** 해당 Day 의 마지막 순서 (없으면 0) */
    int maxSeq(@Param("planId") int planId, @Param("dayNo") int dayNo);

    int existsInDay(@Param("planId") int planId, @Param("dayNo") int dayNo, @Param("attractionNo") int attractionNo);

    /** 관광지의 시도·구군 코드와 이름 (지역 블록 검증·자동 묶기) */
    List<Attraction> selectAreas(@Param("nos") Collection<Integer> nos);
}
