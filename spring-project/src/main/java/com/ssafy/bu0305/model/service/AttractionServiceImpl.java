package com.ssafy.bu0305.model.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.Hotplace;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.SearchCondition;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.mapper.HotplaceMapper;
import com.ssafy.bu0305.util.GeoUtil;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AttractionServiceImpl implements AttractionService {

    private static final int MAX_SIZE = 50;

    private static final double NEARBY_KM = 5.0;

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
