package com.ssafy.bu0305.model.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.bu0305.model.dto.Notice;
import com.ssafy.bu0305.model.dto.NoticeSearch;

@Mapper
public interface NoticeMapper {

    List<Notice> selectList(NoticeSearch cond);

    int count(NoticeSearch cond);

    Notice selectById(int noticeId);

    int insert(Notice notice);

    int update(Notice notice);

    int delete(int noticeId);

    int increaseHit(int noticeId);

    /** 메인 화면 : 최근 공지 */
    List<Notice> selectRecent(@Param("size") int size);
}
