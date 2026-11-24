package com.ssafy.bu0305.model.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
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
@Transactional(readOnly = true)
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

        // 1) 관광공사가 준 대표 사진 (빈 값·중복 제외)
        for (String url : new String[] { a.getFirstImage1(), a.getFirstImage2() }) {
            if (url != null && !url.isBlank() && seen.add(url)) {
                photos.add(new Photo(url, "TOUR_API", a.getTitle(), null));
            }
        }
        // 2) 반경 3km 안의 회원 핫플 사진
        if (a.getLatitude() != null && a.getLongitude() != null) {
            hotplaceMapper.selectNearbyCandidates(a.getLatitude(), a.getLongitude(), 0.03, 40).stream()
                    .filter(h -> GeoUtil.km(a.getLatitude(), a.getLongitude(), h.getLatitude(), h.getLongitude()) <= HOTPLACE_KM)
                    .limit(HOTPLACE_MAX)
                    .forEach(h -> {
                        if (seen.add(h.getImagePath())) {
                            photos.add(new Photo(h.getImagePath(), "HOTPLACE", h.getTitle(), h.getHotplaceId()));
                        }
                    });
        }
        // 3) 관광공사 detailImage2 (키가 있을 때만, 실패하면 무시)
        for (String url : tourPhotoClient.images(a.getContentId())) {
            if (seen.add(url)) {
                photos.add(new Photo(url, "TOUR_API", a.getTitle(), null));
            }
        }
        return photos;
    }
}
