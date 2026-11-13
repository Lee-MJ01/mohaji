package com.ssafy.bu0305.model.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.ssafy.bu0305.model.dto.ContentType;
import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.dto.Sido;

@Mapper
public interface RegionMapper {

    List<Sido> selectSidos();

    List<Gugun> selectGuguns(int sidoCode);

    List<ContentType> selectContentTypes();
}
