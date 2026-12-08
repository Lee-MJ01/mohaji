package com.ssafy.bu0305.taste;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface TasteMapper {

    TasteRow find(@Param("userId") String userId);

    /** 이 사람들 중 취향을 저장한 사람만 */
    List<TasteRow> findAll(@Param("userIds") List<String> userIds);

    int upsert(TasteRow row);

    int delete(@Param("userId") String userId);

    // ---------- 여행방 추천 ----------

    /** 방 찜이 가장 많은 시도 (찜이 없으면 null) */
    Integer topWishSido(@Param("roomId") String roomId);

    /** 이 지역 관광지 중 추천 후보 (사진 있는 것, 숙박·축제·코스 빼고, 방에 이미 찜한 곳 빼고) */
    List<com.ssafy.bu0305.model.dto.Attraction> candidates(@Param("roomId") String roomId, @Param("sidoCode") int sidoCode,
            @Param("gugunCode") Integer gugunCode, @Param("limit") int limit);
}
