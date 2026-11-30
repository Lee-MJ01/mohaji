package com.ssafy.bu0305.model.service;

import java.util.List;
import java.util.Map;

import org.springframework.web.multipart.MultipartFile;

import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.Hotplace;
import com.ssafy.bu0305.model.dto.HotplaceForm;
import com.ssafy.bu0305.model.dto.HotplaceSearch;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PageResponse;

/** 회원 핫플레이스 (F105) : 사진 업로드, 지도 위치, 좋아요 */
public interface HotplaceService {

    /** login 은 null 가능 (좋아요 여부 계산용) */
    PageResponse<Hotplace> list(HotplaceSearch cond, Member login);

    Hotplace get(int hotplaceId, Member login);

    int create(Member login, HotplaceForm form, MultipartFile image);

    /** image 가 null 또는 비어 있으면 기존 사진 유지 */
    void modify(Member login, int hotplaceId, HotplaceForm form, MultipartFile image);

    void remove(Member login, int hotplaceId);

    /** 관리자 삭제 (소유자 검사 없음, 사진 파일도 지움) : 지운 핫플을 돌려준다. 없으면 404 */
    Hotplace removeByAdmin(int hotplaceId);

    /** 좋아요 켜기 또는 끄기 : liked, likeCount 를 돌려준다 */
    Map<String, Object> like(Member login, int hotplaceId, boolean on);

    /** 이 핫플 근처(반경 5km)의 관광지 */
    List<Attraction> nearbyAttractions(int hotplaceId, int size);
}
