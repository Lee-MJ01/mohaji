package com.ssafy.bu0305.model.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.ssafy.bu0305.model.dto.Board;
import com.ssafy.bu0305.model.dto.BoardSearch;

@Mapper
public interface BoardMapper {

    List<Board> selectList(BoardSearch cond);

    int count(BoardSearch cond);

    Board selectById(int boardId);

    int insert(Board board);

    int update(Board board);

    int delete(int boardId);

    int increaseHit(int boardId);

    /** 마이페이지 : 내가 쓴 글 수 */
    int countByUser(String userId);
}
