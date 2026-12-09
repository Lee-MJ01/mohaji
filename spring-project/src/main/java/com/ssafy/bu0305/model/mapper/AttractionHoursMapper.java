package com.ssafy.bu0305.model.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.bu0305.model.dto.AttractionHoursRow;

@Mapper
public interface AttractionHoursMapper {

    AttractionHoursRow selectByNo(@Param("attractionNo") int attractionNo);

    List<AttractionHoursRow> selectByNos(@Param("nos") List<Integer> nos);

    int upsert(AttractionHoursRow row);
}
