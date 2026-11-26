package com.ssafy.bu0305.model.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.ssafy.bu0305.model.dto.QnaAnswer;
import com.ssafy.bu0305.model.dto.QnaQuestion;
import com.ssafy.bu0305.model.dto.QnaSearch;

@Mapper
public interface QnaMapper {

    List<QnaQuestion> search(QnaSearch cond);

    int count(QnaSearch cond);

    QnaQuestion findById(int qnaId);

    int insert(QnaQuestion q);

    int update(QnaQuestion q);

    int delete(int qnaId);

    int increaseHit(int qnaId);

    List<QnaAnswer> findAnswers(int qnaId);

    QnaAnswer findAnswerById(int answerId);

    int insertAnswer(QnaAnswer a);

    int updateAnswer(QnaAnswer a);

    int deleteAnswer(int answerId);
}
