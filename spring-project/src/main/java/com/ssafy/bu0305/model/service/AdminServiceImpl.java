package com.ssafy.bu0305.model.service;

import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.AdminStats;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.mapper.AdminMapper;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.mapper.RegionMapper;
import com.ssafy.bu0305.util.SidoZcode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminServiceImpl implements AdminService {

    private static final Set<Integer> TYPES = Set.of(12, 14, 15, 25, 28, 32, 38, 39);

    private final AdminMapper adminMapper;
    private final AttractionMapper attractionMapper;
    private final RegionMapper regionMapper;
    private final FileStorageService fileStorage;

    @Override
    public AdminStats stats() {
        return adminMapper.selectStats();
    }

    @Override
    @Transactional
    public int createAttraction(Attraction a) {
        validate(a);
        attractionMapper.insert(a);
        return a.getNo();
    }

    @Override
    @Transactional
    public void updateAttraction(int no, Attraction a) {
        if (attractionMapper.selectByNo(no) == null) {
            throw ApiException.notFound("해당 관광지를 찾을 수 없어요.");
        }
        validate(a);
        a.setNo(no);
        attractionMapper.update(a);
    }

    @Override
    @Transactional
    public void deleteAttraction(int no) {
        if (attractionMapper.selectByNo(no) == null) {
            throw ApiException.notFound("해당 관광지를 찾을 수 없어요.");
        }
        if (attractionMapper.countPlanReferences(no) > 0) {
            throw ApiException.conflict("여행 계획에 담긴 관광지는 지울 수 없어요.");
        }
        attractionMapper.delete(no);
    }

    @Override
    public String uploadAttractionImage(MultipartFile file) {
        return fileStorage.saveImage(file, "attractions");
    }

    /** 필수 : 이름·유형·시도·좌표. 열 길이는 attractions 테이블 정의에 맞춘다 */
    void validate(Attraction a) {
        String title = trim(a.getTitle());
        if (title == null || title.length() > 200) {
            throw ApiException.badRequest("관광지 이름은 1~200자로 입력해 주세요.");
        }
        a.setTitle(title);
        if (a.getContentTypeId() == null || !TYPES.contains(a.getContentTypeId())) {
            throw ApiException.badRequest("장소 유형을 골라 주세요.");
        }
        if (a.getAreaCode() == null || SidoZcode.of(a.getAreaCode()) == null) {
            throw ApiException.badRequest("시·도를 골라 주세요.");
        }
        if (a.getSiGunGuCode() != null && regionMapper.selectGuguns(a.getAreaCode()).stream()
                .noneMatch(g -> g.getGugunCode() == a.getSiGunGuCode())) {
            throw ApiException.badRequest("구·군이 시·도와 맞지 않아요.");
        }
        if (a.getLatitude() == null || a.getLongitude() == null) {
            throw ApiException.badRequest("지도에서 위치를 골라 주세요.");
        }
        if (a.getLatitude() < 33 || a.getLatitude() > 39 || a.getLongitude() < 124 || a.getLongitude() > 132) {
            throw ApiException.badRequest("대한민국 안의 위치를 골라 주세요.");
        }
        a.setFirstImage1(limit(trim(a.getFirstImage1()), 100, "사진 주소는 100자까지예요."));
        a.setFirstImage2(limit(trim(a.getFirstImage2()), 100, "사진 주소는 100자까지예요."));
        a.setTel(limit(trim(a.getTel()), 20, "전화번호는 20자까지예요."));
        a.setAddr1(limit(trim(a.getAddr1()), 100, "주소는 100자까지예요."));
        a.setAddr2(limit(trim(a.getAddr2()), 100, "상세 주소는 100자까지예요."));
        a.setHomepage(limit(trim(a.getHomepage()), 1000, "홈페이지 주소는 1000자까지예요."));
        a.setOverview(limit(trim(a.getOverview()), 10000, "소개는 10000자까지예요."));
    }

    private static String trim(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private static String limit(String s, int max, String message) {
        if (s != null && s.length() > max) {
            throw ApiException.badRequest(message);
        }
        return s;
    }
}
