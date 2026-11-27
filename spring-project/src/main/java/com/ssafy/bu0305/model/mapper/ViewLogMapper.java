package com.ssafy.bu0305.model.mapper;

import java.time.LocalDateTime;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.bu0305.model.dto.ViewTarget;

/** 조회 기록(view_logs)과 대상 테이블의 hit / engaged_hit */
@Mapper
public interface ViewLogMapper {

    /** INSERT IGNORE : 이 구간에 처음 본 것이면 1, 이미 본 것이면 0 */
    int insertIgnore(@Param("target") ViewTarget target, @Param("targetId") int targetId,
            @Param("viewerKey") String viewerKey, @Param("slotStart") LocalDateTime slotStart);

    /** since 이후 가장 최근 조회 기록 하나를 참여로 표시. 표시했으면 1, 기록이 없거나 이미 참여면 0 */
    int markEngaged(@Param("target") ViewTarget target, @Param("targetId") int targetId,
            @Param("viewerKey") String viewerKey, @Param("since") LocalDateTime since);

    int increaseHit(@Param("target") ViewTarget target, @Param("targetId") int targetId);

    int increaseEngagedHit(@Param("target") ViewTarget target, @Param("targetId") int targetId);

    int deleteBefore(@Param("before") LocalDateTime before);
}
