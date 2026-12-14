package com.ssafy.bu0305.controller.api;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.Viewer;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.AttractionHours;
import com.ssafy.bu0305.model.dto.MapPointsResult;
import com.ssafy.bu0305.model.dto.PlaceReviews;
import com.ssafy.bu0305.model.dto.ReviewSummary;
import com.ssafy.bu0305.model.dto.Photo;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.SearchCondition;
import com.ssafy.bu0305.model.service.AttractionHoursService;
import com.ssafy.bu0305.model.service.AttractionService;
import com.ssafy.bu0305.model.service.PhotoService;
import com.ssafy.bu0305.model.service.PlaceReviewService;
import com.ssafy.bu0305.model.service.PopularRegionService;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;

/** 관광지 조회 (F101 ~ F103) */
@RestController
@RequestMapping("/api/attractions")
@RequiredArgsConstructor
public class AttractionRestController {

    private final AttractionService attractionService;
    private final AttractionHoursService attractionHoursService;
    private final PhotoService photoService;
    private final PopularRegionService popularRegionService;
    private final PlaceReviewService placeReviewService;

    /** 지역(시도·구군) / 콘텐츠 유형 / 키워드 검색 + 페이징 */
    @GetMapping
    public PageResponse<Attraction> search(@ModelAttribute SearchCondition cond, HttpServletRequest request) {
        // 공개 목록·편집기 정렬만 허용하고 내부용 ai·seed는 비운다
        String s = cond.getSort();
        if (!SearchCondition.SORT_POPULAR.equals(s) && !SearchCondition.SORT_NAME.equals(s)
                && !SearchCondition.SORT_DISTANCE.equals(s) && !SearchCondition.SORT_RELEVANCE.equals(s)) {
            cond.setSort(null);
        }
        cond.setSeed(null);
        PageResponse<Attraction> result = attractionService.search(cond);
        if (cond.getSidoCode() != null && cond.getPage() == 1) {
            Viewer viewer = Viewer.from(request);
            if (viewer.countable()) {
                popularRegionService.record(cond.getSidoCode(), cond.getGugunCode(), PopularRegionService.SEARCH, viewer.key());
            }
        }
        return result;
    }

    /** 지도 범위 안의 장소 점 (가벼운 응답, 최대 500개) : 범위가 너무 넓으면 tooWide, 더 있으면 truncated */
    @GetMapping("/map-points")
    public MapPointsResult mapPoints(@ModelAttribute SearchCondition cond) {
        return attractionService.mapPoints(cond);
    }

    /** 여러 장소의 후기 요약 (지도 팝업·목록 카드 일괄용) → { 장소번호: { count, avg } }, 후기 있는 장소만, 최대 100곳 */
    @GetMapping("/review-summary")
    public Map<Integer, ReviewSummary> reviewSummary(@RequestParam(required = false) String nos) {
        if (nos == null || nos.isBlank()) {
            return Map.of();
        }
        List<Integer> parsed = Arrays.stream(nos.split(","))
                .map(String::trim)
                .filter(s -> s.matches("\\d{1,9}"))
                .map(Integer::parseInt)
                .toList();
        return placeReviewService.summary(parsed);
    }

    /** 장소 후기 : 이 장소를 태그한 게시글 목록 + 평균 별점·별점 분포 */
    @GetMapping("/{no:\\d+}/reviews")
    public PlaceReviews reviews(@PathVariable int no, @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "5") int size) {
        return placeReviewService.reviews(no, page, size);
    }

    /** 메인 추천 */
    @GetMapping("/random")
    public List<Attraction> random(@RequestParam(defaultValue = "6") int size) {
        return attractionService.getRecommendations(size);
    }

    /** 상세 */
    @GetMapping("/{no:\\d+}")
    public Attraction detail(@PathVariable int no, Viewer viewer) {
        Attraction attraction = attractionService.getAttraction(no);
        if (viewer.countable()) {
            popularRegionService.record(attraction.getAreaCode(), attraction.getSiGunGuCode(), PopularRegionService.VIEW, viewer.key());
        }
        return attraction;
    }

    /** 추천 사진 갤러리 (F112) : 대표 사진 + 근처 회원 핫플 사진 */
    @GetMapping("/{no:\\d+}/photos")
    public List<Photo> photos(@PathVariable int no) {
        return photoService.photos(no);
    }

    /** 근처 관광지 / 핫플 (type=attraction | hotplace) */
    @GetMapping("/{no:\\d+}/nearby")
    public Object nearby(@PathVariable int no, @RequestParam(defaultValue = "attraction") String type,
            @RequestParam(defaultValue = "6") int size) {
        return "hotplace".equals(type) ? attractionService.nearbyHotplaces(no, size)
                : attractionService.nearbyAttractions(no, size);
    }

    /** 영업시간·휴무일·브레이크타임 단건 조회 (F4·D6 : 키·정보 없으면 available=false 로 조용히 반환) */
    @GetMapping("/{no:\\d+}/hours")
    public AttractionHours hours(@PathVariable int no) {
        return attractionHoursService.getHours(no);
    }

    /** 영업시간·휴무일·브레이크타임 일괄 조회 (계획 편집기·보기용) */
    @GetMapping("/hours")
    public Map<String, Object> hoursBatch(@RequestParam(required = false) String nos) {
        if (nos == null || nos.isBlank()) {
            return Map.of("items", Map.of());
        }
        List<Integer> parsed = Arrays.stream(nos.split(","))
                .map(String::trim)
                .filter(s -> s.matches("\\d{1,9}"))
                .map(Integer::parseInt)
                .toList();
        return Map.of("items", attractionHoursService.getHoursBatch(parsed));
    }
}
