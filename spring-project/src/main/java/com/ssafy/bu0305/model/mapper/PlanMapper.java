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

    Plan lockPlan(int planId);

    String lockLikeMember(String userId);
    List<Integer> selectLikedPlanIds(String userId);

    int insertLike(@Param("planId") int planId, @Param("userId") String userId);

    int deleteLike(@Param("planId") int planId, @Param("userId") String userId);

    boolean existsLike(@Param("planId") int planId, @Param("userId") String userId);

    int updateLikeCount(int planId);

    int selectLikeCount(int planId);

    List<Plan> selectFeatured(int limit);

    List<Plan> selectMostLiked(int limit);

    List<Plan> selectAdminPlans(@Param("keyword") String keyword, @Param("offset") long offset, @Param("size") int size);

    int countAdminPlans(@Param("keyword") String keyword);

    int updateFeatured(@Param("planId") int planId, @Param("featured") boolean featured, @Param("note") String note);

    int insert(Plan plan);

    int update(Plan plan);

    int delete(int planId);

    /** 마이페이지 : 내 계획 수 */
    int countByUser(String userId);
}
