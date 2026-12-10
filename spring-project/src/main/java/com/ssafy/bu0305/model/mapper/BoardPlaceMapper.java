package com.ssafy.bu0305.model.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.bu0305.model.dto.BoardPlace;
import com.ssafy.bu0305.model.dto.ReviewItem;
import com.ssafy.bu0305.model.dto.ReviewStat;

/** 게시글 장소 태그(board_places)와 장소 후기 집계 */
@Mapper
public interface BoardPlaceMapper {

    /** 글에 태그한 장소들 */
    List<BoardPlace> selectByBoard(int boardId);

    /** 존재하는 관광지 수 (태그 검증용) */
    int countExisting(@Param("nos") List<Integer> nos);

    int insertAll(@Param("boardId") int boardId, @Param("nos") List<Integer> nos);

    int deleteByBoard(int boardId);

    /** 장소 후기 글 목록 (최신순) */
    List<ReviewItem> selectReviews(@Param("attractionNo") int attractionNo, @Param("size") int size,
            @Param("offset") int offset);

    /** 장소 하나의 집계 (후기가 없으면 null) */
    ReviewStat selectStat(int attractionNo);

    /** 여러 장소의 집계 (후기 있는 장소만) */
    List<ReviewStat> selectStats(@Param("nos") List<Integer> nos);
}
