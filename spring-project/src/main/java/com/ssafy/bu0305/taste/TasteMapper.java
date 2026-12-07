package com.ssafy.bu0305.taste;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface TasteMapper {

    TasteRow find(@Param("userId") String userId);

    /** 이 사람들 중 취향을 저장한 사람만 */
    List<TasteRow> findAll(@Param("userIds") List<String> userIds);

    int upsert(TasteRow row);

    int delete(@Param("userId") String userId);
}
