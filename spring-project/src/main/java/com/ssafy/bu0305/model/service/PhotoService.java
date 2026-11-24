package com.ssafy.bu0305.model.service;

import java.util.List;

import com.ssafy.bu0305.model.dto.Photo;

/** 관광지 추천 사진 (F112) */
public interface PhotoService {

    /** 대표 사진 + 반경 3km 회원 핫플 사진(최대 8장) + (키가 있으면) 관광공사 사진 */
    List<Photo> photos(int attractionNo);
}
