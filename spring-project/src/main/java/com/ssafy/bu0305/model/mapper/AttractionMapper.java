package com.ssafy.bu0305.model.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.MapPoint;
import com.ssafy.bu0305.model.dto.PlaceSearch;
import com.ssafy.bu0305.model.dto.SearchCondition;

@Mapper
public interface AttractionMapper {

    /** 조건 검색 (페이징) - F101, F102, F103 */
    List<Attraction> selectList(SearchCondition cond);

    /** 지도 범위 안의 가벼운 점 목록 (cond.size 만큼, 인기순) */
    List<MapPoint> selectMapPoints(SearchCondition cond);

    /** 조건 검색 건수 */
    int count(SearchCondition cond);

    /** 상세 */
    Attraction selectByNo(int no);

    /** 여러 번호의 관광지를 한 번에 조회 (좌표 보강·영업시간 조회용) */
    List<Attraction> selectByNos(@Param("nos") List<Integer> nos);

    /** 위경도 박스(±delta) 안의 같은 유형 관광지를 가까운 순으로 (AI 초안 1클릭 장소 교체 후보) */
    List<Attraction> selectNearbyByTypes(@Param("sidoCode") Integer sidoCode,
            @Param("contentTypeIds") List<Integer> contentTypeIds,
            @Param("lat") double lat, @Param("lng") double lng, @Param("delta") double delta,
            @Param("excludeNos") List<Integer> excludeNos, @Param("limit") int limit);

    /** AI 도구 : 낱말이 이름이나 설명에 들어 있는 곳 (이름에 있는 것·여러 낱말이 맞는 것 먼저). words 가 비면 지역·유형만으로 고른다 */
    List<Attraction> selectByWords(@Param("sidoCode") Integer sidoCode, @Param("gugunCode") Integer gugunCode,
            @Param("contentTypeId") Integer contentTypeId, @Param("words") List<String> words,
            @Param("limit") int limit);

    /** AI 도구 : 낱말 묶음이 맞는 곳을 (종류 → 구군 → 맞은 낱말 수 → 같은 이름 → 유형) 순으로. 설명 앞부분도 함께 준다 */
    List<Attraction> selectPlaces(PlaceSearch cond);

    /** AI 도구 : 이름이 names 중 하나와 겹치는 곳 (한쪽이 다른 쪽에 들어 있음, 띄어쓰기 무시, 관광지·짧은 이름 먼저). sidoCodes 가 비면 전국 */
    List<Attraction> selectByNames(@Param("sidoCodes") List<Integer> sidoCodes, @Param("names") List<String> names);

    /** 번호와 설명 앞부분만 (목록 조회 결과에 설명을 붙일 때) */
    List<Attraction> selectOverviews(@Param("nos") List<Integer> nos);

    /** 메인 화면 추천 (이미지가 있는 관광지 중 무작위) */
    List<Attraction> selectRandom(@Param("size") int size);

    /** 위경도 박스(±delta) 안의 관광지를 가까운 순으로 (거리 필터는 서비스에서) */
    List<Attraction> selectNearby(@Param("lat") double lat, @Param("lng") double lng, @Param("delta") double delta,
            @Param("size") int size, @Param("excludeNo") Integer excludeNo);

    /** 일정 후보 : 사용자가 말한 이름이 들어간 장소 (같은 시도 전체, 띄어쓰기 무시).
     * 이름이 같은 것 → 괄호 설명·앞의 지역 이름을 빼면 같은 것 → 괄호 안이 같은 관광지 → 관광지·문화시설 → 짧은 것 순.
     * "불국사"가 "불국사밀면"보다 "경주 불국사 [유네스코 세계유산]"을 먼저 고르게 한다 */
    List<Attraction> selectByTitleKeyword(@Param("sidoCode") int sidoCode, @Param("keyword") String keyword,
            @Param("limit") int limit);

    /** 일정 후보 : 공개 계획에 많이 담긴 순 → 이미지 있는 순 → seed 로 섞은 순. gugunCode 가 null 이면 시도 전체. 같은 seed 면 같은 결과다 */
    List<Attraction> selectPopularCandidates(@Param("sidoCode") int sidoCode, @Param("gugunCode") Integer gugunCode,
            @Param("contentTypeIds") List<Integer> contentTypeIds, @Param("limit") int limit,
            @Param("seed") int seed);

    /** 일정 후보 : 요청 테마의 장소 이름 또는 유형에 맞는 관광지 */
    List<Attraction> selectThemedCandidates(@Param("sidoCode") int sidoCode, @Param("gugunCode") Integer gugunCode,
            @Param("keywords") List<String> keywords, @Param("types") List<Integer> types,
            @Param("size") int size, @Param("seed") int seed);

    /** 일정 식사 후보 : 직전 장소 근처의 음식점을 거리순으로 찾는다 */
    List<Attraction> selectNearbyRestaurants(@Param("sidoCode") int sidoCode, @Param("gugunCode") Integer gugunCode,
            @Param("lat") double lat, @Param("lng") double lng, @Param("delta") double delta, @Param("size") int size);

    /** 화면 속 AI 추천 후보 (개요·인기도 포함, 지역·범위·유형·키워드·제외·가까운 순 반영) */
    List<Attraction> selectRecommendCandidates(@Param("sidoCode") Integer sidoCode,
            @Param("gugunCode") Integer gugunCode, @Param("minLat") Double minLat, @Param("maxLat") Double maxLat,
            @Param("minLng") Double minLng, @Param("maxLng") Double maxLng,
            @Param("contentTypeIds") List<Integer> contentTypeIds, @Param("keywords") List<String> keywords,
            @Param("excludeNos") List<Integer> excludeNos, @Param("nearLat") Double nearLat,
            @Param("nearLng") Double nearLng, @Param("seed") int seed, @Param("limit") int limit);

    // ---------- 관리자 : 관광지 등록·수정·삭제 ----------

    int insert(Attraction attraction);

    int update(Attraction attraction);

    int delete(int no);

    /** 여행 계획(plan_items)에 담겨 있는 횟수 : 0 이 아니면 삭제할 수 없다 */
    int countPlanReferences(int no);
}
