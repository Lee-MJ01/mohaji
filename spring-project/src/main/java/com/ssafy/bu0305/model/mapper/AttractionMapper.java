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

    /** 위경도 박스(±delta) 안의 관광지를 가까운 순으로 (거리 필터는 서비스에서) */
    List<Attraction> selectNearby(@Param("lat") double lat, @Param("lng") double lng, @Param("delta") double delta,
            @Param("size") int size, @Param("excludeNo") Integer excludeNo);

    /** 일정 후보 : 공개 계획에 많이 담긴 순 → 이미지 있는 순 → no. gugunCode 가 null 이면 시도 전체 */
    List<Attraction> selectPopularCandidates(@Param("sidoCode") int sidoCode, @Param("gugunCode") Integer gugunCode,
            @Param("contentTypeIds") List<Integer> contentTypeIds, @Param("limit") int limit);

    // ---------- 관리자 : 관광지 등록·수정·삭제 ----------

    int insert(Attraction attraction);

    int update(Attraction attraction);

    int delete(int no);

    /** 여행 계획(plan_items)에 담겨 있는 횟수 : 0 이 아니면 삭제할 수 없다 */
    int countPlanReferences(int no);
}
