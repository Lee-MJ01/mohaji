package com.ssafy.bu0305.model.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.ssafy.bu0305.model.dto.AdminStats;

@Mapper
public interface AdminMapper {

    /** 대시보드 통계 : 한 번의 쿼리로 테이블별 건수 */
    AdminStats selectStats();
}
