package com.ssafy.bu0305.model.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.bu0305.model.dto.PlanChecklistItem;

@Mapper
public interface PlanChecklistMapper {

    List<PlanChecklistItem> selectByPlan(int planId);

    PlanChecklistItem selectById(int itemId);

    int countByPlan(int planId);

    int maxSeq(int planId);

    int insert(PlanChecklistItem item);

    int update(@Param("itemId") int itemId, @Param("title") String title, @Param("checked") Boolean checked);

    int delete(int itemId);
}
