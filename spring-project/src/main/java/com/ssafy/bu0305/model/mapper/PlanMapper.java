package com.ssafy.bu0305.model.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.bu0305.model.dto.Plan;

@Mapper
public interface PlanMapper {

    /** 내 계획 요약 (장소 수·총 경비·대표 사진) */
    List<Plan> selectMine(String userId);

    List<Plan> selectPublic(@Param("offset") int offset, @Param("size") int size, @Param("sort") String sort);

    int countPublic();

    @org.apache.ibatis.annotations.Select("SELECT EXISTS(SELECT 1 FROM room_proposals WHERE plan_id=#{planId})")
    boolean isRoomProposal(int planId);

    Plan selectById(int planId);

    int insert(Plan plan);

    int update(Plan plan);

    int delete(int planId);

    /** 마이페이지 : 내 계획 수 */
    int countByUser(String userId);
}
