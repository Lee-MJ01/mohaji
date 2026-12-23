package com.ssafy.bu0305.model.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.Hotplace;
import com.ssafy.bu0305.model.dto.MapPoint;
import com.ssafy.bu0305.model.dto.MapPointsResult;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.PlaceSearch;
import com.ssafy.bu0305.model.dto.SearchCondition;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.mapper.HotplaceMapper;
import com.ssafy.bu0305.util.GeoUtil;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
// 조회는 트랜잭션을 열지 않는다 : DB 가 멀면 시작·종료 왕복이 조회보다 오래 걸린다
@Transactional(propagation = Propagation.SUPPORTS, readOnly = true)
public class AttractionServiceImpl implements AttractionService {

    private static final int MAX_SIZE = 50;

    private static final double NEARBY_KM = 5.0;

    /** 지도 점 조회 : 위·경도 폭 한도(도)와 최대 개수 */
    static final double MAP_MAX_SPAN = 3.0;
    static final int MAP_MAX_POINTS = 500;

    private final AttractionMapper attractionMapper;
    private final HotplaceMapper hotplaceMapper;

    @Override
    public PageResponse<Attraction> search(SearchCondition cond) {
        // 페이지 값 보정
        cond.setPage(Math.max(cond.getPage(), 1));
        cond.setSize(Math.min(Math.max(cond.getSize(), 1), MAX_SIZE));

        // 키워드 : 공백 제거, LIKE 와일드카드(%, _)는 일반 문자로 검색
        String keyword = cond.getKeyword() == null ? "" : cond.getKeyword().trim();
        cond.setRawKeyword(keyword.isEmpty() ? null : keyword);
        cond.setKeyword(keyword.isEmpty() ? null
                : keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"));

        // 구군은 시도와 함께일 때만 의미가 있다
        if (cond.getSidoCode() == null) {
            cond.setGugunCode(null);
        }
        // 가까운 순 기준은 둘 다 있고 국내 범위일 때만 (아니면 기본 정렬)
        Double lat = cond.getNearLat();
        Double lng = cond.getNearLng();
        if (lat == null || lng == null || lat < 32 || lat > 39.5 || lng < 124 || lng > 132) {
            cond.setNearLat(null);
            cond.setNearLng(null);
        }

        int total = attractionMapper.count(cond);
        List<Attraction> items = total == 0 ? List.of() : attractionMapper.selectList(cond);
        return new PageResponse<>(items, total, cond.getPage(), cond.getSize());
    }

    @Override
    public MapPointsResult mapPoints(SearchCondition cond) {
        Double minLat = cond.getMinLat();
        Double maxLat = cond.getMaxLat();
        Double minLng = cond.getMinLng();
        Double maxLng = cond.getMaxLng();
        if (minLat == null || maxLat == null || minLng == null || maxLng == null
                || minLat < -90 || maxLat > 90 || minLng < -180 || maxLng > 180
                || minLat > maxLat || minLng > maxLng) {
            throw ApiException.badRequest("지도 범위를 알 수 없어요.");
        }
        if (maxLat - minLat > MAP_MAX_SPAN || maxLng - minLng > MAP_MAX_SPAN) {
            return MapPointsResult.wide();
        }
        String keyword = cond.getKeyword() == null ? "" : cond.getKeyword().trim();
        cond.setRawKeyword(keyword.isEmpty() ? null : keyword);
        cond.setKeyword(keyword.isEmpty() ? null
                : keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"));
        // 지도 범위만 본다 (지역 조건은 쓰지 않는다)
        cond.setSidoCode(null);
        cond.setGugunCode(null);
        cond.setPage(1);
        cond.setSize(MAP_MAX_POINTS + 1);

        List<MapPoint> found = attractionMapper.selectMapPoints(cond);
        boolean truncated = found.size() > MAP_MAX_POINTS;
        return new MapPointsResult(truncated ? List.copyOf(found.subList(0, MAP_MAX_POINTS)) : found,
                truncated, false, truncated ? attractionMapper.count(cond) : found.size());
    }

    @Override
    public Attraction getAttraction(int no) {
        Attraction attraction = attractionMapper.selectByNo(no);
        if (attraction == null) {
            throw ApiException.notFound("해당 관광지를 찾을 수 없어요.");
        }
        return attraction;
    }

    @Override
    public List<Attraction> getRecommendations(int size) {
        return attractionMapper.selectRandom(Math.min(Math.max(size, 1), 20));
    }

    @Override
    public List<Attraction> searchByWords(Integer sidoCode, Integer gugunCode, Integer contentTypeId,
            List<String> words, int size) {
        return attractionMapper.selectByWords(sidoCode, gugunCode, contentTypeId,
                words.stream().map(AttractionServiceImpl::escapeLike).toList(), Math.min(Math.max(size, 1), MAX_SIZE));
    }

    @Override
    public List<Attraction> searchPlaces(PlaceSearch cond) {
        cond.setWords(cond.getWords().stream()
                .map(terms -> terms.stream().map(AttractionServiceImpl::escapeLike).toList()).toList());
        return attractionMapper.selectPlaces(cond);
    }

    @Override
    public List<Attraction> findByNames(List<Integer> sidoCodes, List<String> names) {
        if (names.isEmpty()) {
            return List.of();
        }
        return attractionMapper.selectByNames(sidoCodes, names);
    }

    @Override
    public void fillOverviews(List<Attraction> items) {
        List<Integer> nos = items.stream().filter(a -> a.getOverview() == null).map(Attraction::getNo).toList();
        if (nos.isEmpty()) {
            return;
        }
        Map<Integer, String> found = new HashMap<>();
        attractionMapper.selectOverviews(nos).forEach(a -> found.put(a.getNo(), a.getOverview()));
        items.stream().filter(a -> a.getOverview() == null).forEach(a -> a.setOverview(found.get(a.getNo())));
    }

    private static String escapeLike(String word) {
        return word.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    @Override
    public List<Attraction> nearbyAttractions(int no, int size) {
        Attraction base = getAttraction(no);
        if (base.getLatitude() == null || base.getLongitude() == null) {
            return List.of();
        }
        int limit = Math.min(Math.max(size, 1), 20);
        return attractionMapper.selectNearby(base.getLatitude(), base.getLongitude(), 0.06, 60, no).stream()
                .peek(a -> a.setDistanceKm(round1(GeoUtil.km(base.getLatitude(), base.getLongitude(),
                        a.getLatitude(), a.getLongitude()))))
                .filter(a -> a.getDistanceKm() <= NEARBY_KM)
                .sorted(java.util.Comparator.comparing(Attraction::getDistanceKm))
                .limit(limit)
                .toList();
    }

    @Override
    public List<Hotplace> nearbyHotplaces(int no, int size) {
        Attraction base = getAttraction(no);
        if (base.getLatitude() == null || base.getLongitude() == null) {
            return List.of();
        }
        int limit = Math.min(Math.max(size, 1), 20);
        return hotplaceMapper.selectNearbyCandidates(base.getLatitude(), base.getLongitude(), 0.06, 60).stream()
                .peek(h -> h.setDistanceKm(round1(GeoUtil.km(base.getLatitude(), base.getLongitude(),
                        h.getLatitude(), h.getLongitude()))))
                .filter(h -> h.getDistanceKm() <= NEARBY_KM)
                .sorted(java.util.Comparator.comparing(Hotplace::getDistanceKm))
                .limit(limit)
                .toList();
    }

    private static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
