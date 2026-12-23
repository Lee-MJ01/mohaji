package com.ssafy.bu0305.model.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.external.TourPhotoClient;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.Photo;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.mapper.HotplaceMapper;
import com.ssafy.bu0305.util.GeoUtil;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
// 조회는 트랜잭션을 열지 않는다 : DB 가 멀면 시작·종료 왕복이 조회보다 오래 걸린다
@Transactional(propagation = Propagation.SUPPORTS, readOnly = true)
public class PhotoServiceImpl implements PhotoService {

    private static final double HOTPLACE_KM = 3.0;
    private static final int HOTPLACE_MAX = 8;

    private final AttractionMapper attractionMapper;
    private final HotplaceMapper hotplaceMapper;
    private final TourPhotoClient tourPhotoClient;

    @Override
    public List<Photo> photos(int attractionNo) {
        Attraction a = attractionMapper.selectByNo(attractionNo);
        if (a == null) {
            throw ApiException.notFound("해당 관광지를 찾을 수 없어요.");
        }
        List<Photo> photos = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();

        // 1) 관광공사가 준 대표 사진 (first_image2 는 first_image1 의 썸네일이라 1번이 없을 때만 쓴다)
        String primary = hasText(a.getFirstImage1()) ? a.getFirstImage1() : a.getFirstImage2();
        if (hasText(primary) && seen.add(canonicalUrl(primary))) {
            photos.add(new Photo(primary.trim(), "TOUR_API", a.getTitle(), null));
        }
        // 2) 반경 3km 안의 회원 핫플 사진
        if (a.getLatitude() != null && a.getLongitude() != null) {
            hotplaceMapper.selectNearbyCandidates(a.getLatitude(), a.getLongitude(), 0.03, 40).stream()
                    .filter(h -> hasText(h.getImagePath()))
                    .filter(h -> GeoUtil.km(a.getLatitude(), a.getLongitude(), h.getLatitude(), h.getLongitude()) <= HOTPLACE_KM)
                    .limit(HOTPLACE_MAX)
                    .forEach(h -> {
                        if (seen.add(canonicalUrl(h.getImagePath()))) {
                            photos.add(new Photo(h.getImagePath().trim(), "HOTPLACE", h.getTitle(), h.getHotplaceId()));
                        }
                    });
        }
        // 3) 관광공사 detailImage2 (키가 있을 때만, 실패하면 무시)
        for (String url : tourPhotoClient.images(a.getContentId())) {
            if (hasText(url) && seen.add(canonicalUrl(url))) {
                photos.add(new Photo(url.trim(), "TOUR_API", a.getTitle(), null));
            }
        }
        return photos;
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }

    /** http/https 차이 및 관광공사 썸네일(_image3_ vs _image2_)을 같은 사진으로 본다 */
    static String canonicalUrl(String url) {
        String norm = url.trim().replaceFirst("^https?://", "//");
        int q = norm.indexOf('?');
        if (q >= 0) {
            norm = norm.substring(0, q);
        }
        return norm.replace("_image3_", "_image2_").toLowerCase(java.util.Locale.ROOT);
    }
}
