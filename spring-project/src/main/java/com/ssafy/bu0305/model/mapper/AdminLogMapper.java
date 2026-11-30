package com.ssafy.bu0305.model.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.bu0305.model.dto.AdminLog;

@Mapper
public interface AdminLogMapper {

    int insert(AdminLog log);

    /** 최근 관리 기록 (최신순) */
    List<AdminLog> selectRecent(@Param("limit") int limit);
}
