package com.ssafy.bu0305.model.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.bu0305.model.dto.Comment;

@Mapper
public interface CommentMapper {

    List<Comment> selectByBoard(int boardId);

    Comment selectById(int commentId);

    int insert(Comment comment);

    int update(@Param("commentId") int commentId, @Param("content") String content);

    int delete(int commentId);
}
