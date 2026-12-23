package com.ssafy.bu0305.model.service;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.Hotplace;
import com.ssafy.bu0305.model.dto.HotplaceForm;
import com.ssafy.bu0305.model.dto.HotplaceSearch;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.mapper.HotplaceMapper;
import com.ssafy.bu0305.model.mapper.PlanMapper;
import com.ssafy.bu0305.util.GeoUtil;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
// 조회는 트랜잭션을 열지 않는다 : DB 가 멀면 시작·종료 왕복이 조회보다 오래 걸린다
@Transactional(propagation = Propagation.SUPPORTS, readOnly = true)
public class HotplaceServiceImpl implements HotplaceService {

    private static final int MAX_SIZE = 50;
    private static final Set<Integer> TYPES = Set.of(12, 14, 15, 25, 28, 32, 38, 39);
    private static final double NEARBY_KM = 5.0;

    private final HotplaceMapper hotplaceMapper;
    private final AttractionMapper attractionMapper;
    private final FileStorageService fileStorage;
    private final PlanMapper planMapper; // 회원 행 잠금(lockLikeMember) 재사용

    @Override
    public PageResponse<Hotplace> list(HotplaceSearch cond, Member login) {
        cond.setPage(Math.max(cond.getPage(), 1));
        cond.setSize(Math.min(Math.max(cond.getSize(), 1), MAX_SIZE));
        String s = cond.getSort();
        cond.setSort("popular".equals(s) ? "popular" : "views".equals(s) ? "views" : "latest");
        cond.setLoginUserId(login == null ? null : login.getUserId());
        cond.setAuthorUserId(null);
        if (Boolean.TRUE.equals(cond.getMine())) {
            if (login == null) {
                return new PageResponse<>(List.of(), 0, cond.getPage(), cond.getSize());
            }
            cond.setAuthorUserId(login.getUserId());
        }

        int total = hotplaceMapper.count(cond);
        List<Hotplace> items = total == 0 ? List.of() : hotplaceMapper.selectList(cond);
        return new PageResponse<>(items, total, cond.getPage(), cond.getSize());
    }

    @Override
    public Hotplace get(int hotplaceId, Member login) {
        Hotplace h = hotplaceMapper.selectById(hotplaceId, login == null ? null : login.getUserId());
        if (h == null) {
            throw ApiException.notFound("핫플레이스를 찾을 수 없어요.");
        }
        return h;
    }

    @Override
    @Transactional
    public int create(Member login, HotplaceForm form, MultipartFile image) {
        validate(form);
        if (image == null || image.isEmpty()) {
            throw ApiException.badRequest("사진을 골라 주세요.");
        }
        String path = fileStorage.saveImage(image, "hotplaces");
        try {
            Hotplace h = toHotplace(form);
            h.setUserId(login.getUserId());
            h.setImagePath(path);
            h.setOriginalName(cut(image.getOriginalFilename(), 255));
            h.setSidoCode(hotplaceMapper.nearestSido(form.getLatitude(), form.getLongitude()));
            hotplaceMapper.insert(h);
            return h.getHotplaceId();
        } catch (RuntimeException e) {
            fileStorage.delete(path); // DB 저장에 실패하면 올린 파일도 정리
            throw e;
        }
    }

    @Override
    @Transactional
    public void modify(Member login, int hotplaceId, HotplaceForm form, MultipartFile image) {
        Hotplace current = hotplaceMapper.selectById(hotplaceId, null);
        if (current == null) {
            throw ApiException.notFound("핫플레이스를 찾을 수 없어요.");
        }
        if (!current.getUserId().equals(login.getUserId())) {
            throw ApiException.forbidden("작성자만 할 수 있어요.");
        }
        validate(form);

        Hotplace h = toHotplace(form);
        h.setHotplaceId(hotplaceId);
        h.setSidoCode(hotplaceMapper.nearestSido(form.getLatitude(), form.getLongitude()));
        boolean replace = image != null && !image.isEmpty();
        String newPath = replace ? fileStorage.saveImage(image, "hotplaces") : null;
        h.setImagePath(replace ? newPath : current.getImagePath());
        h.setOriginalName(replace ? cut(image.getOriginalFilename(), 255) : current.getOriginalName());
        try {
            hotplaceMapper.update(h);
        } catch (RuntimeException e) {
            if (newPath != null) {
                fileStorage.delete(newPath);
            }
            throw e;
        }
        if (replace) {
            fileStorage.delete(current.getImagePath()); // DB 처리 성공 후 이전 파일 삭제
        }
    }

    @Override
    @Transactional
    public void remove(Member login, int hotplaceId) {
        Hotplace current = hotplaceMapper.selectById(hotplaceId, null);
        if (current == null) {
            throw ApiException.notFound("핫플레이스를 찾을 수 없어요.");
        }
        if (!current.getUserId().equals(login.getUserId())) {
            throw ApiException.forbidden("작성자만 할 수 있어요.");
        }
        hotplaceMapper.delete(hotplaceId);
        fileStorage.delete(current.getImagePath());
    }

    @Override
    @Transactional
    public Hotplace removeByAdmin(int hotplaceId) {
        Hotplace current = hotplaceMapper.selectById(hotplaceId, null);
        if (current == null) {
            throw ApiException.notFound("핫플레이스를 찾을 수 없어요.");
        }
        hotplaceMapper.delete(hotplaceId);
        fileStorage.delete(current.getImagePath());
        return current;
    }

    @Override
    @Transactional
    public Map<String, Object> like(Member login, int hotplaceId, boolean on) {
        // 탈퇴와 순서를 맞추도록 회원 행부터 잠근다.
        if (planMapper.lockLikeMember(login.getUserId()) == null) {
            throw ApiException.unauthorized("다시 로그인해 주세요.");
        }
        // 좋아요 추가의 FK 공유 잠금 뒤에 수를 고치면 동시 요청끼리 교착되므로 핫플 행부터 잠근다.
        if (hotplaceMapper.lockHotplace(hotplaceId) == null) {
            throw ApiException.notFound("핫플레이스를 찾을 수 없어요.");
        }
        if (on) {
            if (hotplaceMapper.insertLike(hotplaceId, login.getUserId()) == 1) {
                hotplaceMapper.adjustLikeCount(hotplaceId, 1);
            }
        } else if (hotplaceMapper.deleteLike(hotplaceId, login.getUserId()) == 1) {
            hotplaceMapper.adjustLikeCount(hotplaceId, -1);
        }
        Map<String, Object> res = new HashMap<>();
        res.put("liked", on);
        res.put("likeCount", hotplaceMapper.selectLikeCount(hotplaceId));
        return res;
    }

    @Override
    public List<Attraction> nearbyAttractions(int hotplaceId, int size) {
        Hotplace h = get(hotplaceId, null);
        int limit = Math.min(Math.max(size, 1), 20);
        return attractionMapper.selectNearby(h.getLatitude(), h.getLongitude(), 0.06, 60, null).stream()
                .peek(a -> a.setDistanceKm(round1(GeoUtil.km(h.getLatitude(), h.getLongitude(),
                        a.getLatitude(), a.getLongitude()))))
                .filter(a -> a.getDistanceKm() <= NEARBY_KM)
                .sorted(Comparator.comparing(Attraction::getDistanceKm))
                .limit(limit)
                .toList();
    }

    // ------------------------------------------------------------------

    private Hotplace toHotplace(HotplaceForm f) {
        Hotplace h = new Hotplace();
        h.setTitle(f.getTitle());
        h.setContentTypeId(f.getContentTypeId());
        h.setVisitDate(f.getVisitDate());
        h.setDescription(f.getDescription());
        h.setLatitude(f.getLatitude());
        h.setLongitude(f.getLongitude());
        h.setAddress(f.getAddress());
        return h;
    }

    /** 제목 1~100, 유형, 다녀온 날(오늘까지), 대한민국 범위 좌표, 설명 2000자 */
    void validate(HotplaceForm f) {
        String title = f.getTitle() == null ? "" : f.getTitle().trim();
        if (title.isEmpty() || title.length() > 100) {
            throw ApiException.badRequest("장소 이름은 1~100자로 입력해 주세요.");
        }
        f.setTitle(title);
        if (f.getContentTypeId() == null || !TYPES.contains(f.getContentTypeId())) {
            throw ApiException.badRequest("장소 유형을 골라 주세요.");
        }
        if (f.getVisitDate() == null) {
            throw ApiException.badRequest("다녀온 날을 골라 주세요.");
        }
        if (f.getVisitDate().isAfter(LocalDate.now())) {
            throw ApiException.badRequest("다녀온 날은 오늘까지만 고를 수 있어요.");
        }
        if (f.getLatitude() == null || f.getLongitude() == null) {
            throw ApiException.badRequest("지도에서 위치를 골라 주세요.");
        }
        if (f.getLatitude() < 33 || f.getLatitude() > 39 || f.getLongitude() < 124 || f.getLongitude() > 132) {
            throw ApiException.badRequest("대한민국 안의 위치를 골라 주세요.");
        }
        String desc = f.getDescription() == null ? null : f.getDescription().trim();
        if (desc != null && desc.length() > 2000) {
            throw ApiException.badRequest("설명은 2000자까지예요.");
        }
        f.setDescription(desc == null || desc.isEmpty() ? null : desc);
        String addr = f.getAddress() == null ? null : f.getAddress().trim();
        f.setAddress(addr == null || addr.isEmpty() ? null : cut(addr, 200));
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }

    private static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
