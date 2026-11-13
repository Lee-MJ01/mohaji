package com.ssafy.bu0305.model.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.SearchCondition;

@Mapper
public interface AttractionMapper {

    /** 조건 검색 (페이징) - F101, F102, F103 */
    List<Attraction> selectList(SearchCondition cond);

    /** 조건 검색 건수 */
    int count(SearchCondition cond);

    /** 상세 */
    Attraction selectByNo(int no);

    /** 메인 화면 추천 (이미지가 있는 관광지 중 무작위) */
    List<Attraction> selectRandom(@Param("size") int size);
}
