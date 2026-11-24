package com.ssafy.bu0305.model.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.bu0305.model.dto.News;
import com.ssafy.bu0305.model.dto.NewsSearch;

@Mapper
public interface NewsMapper {

    /** INSERT IGNORE : link_hash 가 이미 있으면 0, 새로 저장했으면 1 */
    int insertIgnore(News news);

    List<News> selectList(NewsSearch cond);

    int count(NewsSearch cond);

    int countAll();

    /** 보관 기간(일)이 지난 기사 삭제 */
    int deleteOlderThan(@Param("days") int days);
}
