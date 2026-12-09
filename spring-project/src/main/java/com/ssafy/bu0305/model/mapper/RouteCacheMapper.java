package com.ssafy.bu0305.model.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 길찾기 구간 경로 저장 (route_cache) */
@Mapper
public interface RouteCacheMapper {

    String find(String cacheKey);

    int insert(@Param("cacheKey") String cacheKey, @Param("body") String body);
}
