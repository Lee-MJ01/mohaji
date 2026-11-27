package com.ssafy.bu0305.controller.api;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.auth.Viewer;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.Hotplace;
import com.ssafy.bu0305.model.dto.HotplaceForm;
import com.ssafy.bu0305.model.dto.HotplaceSearch;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.ViewTarget;
import com.ssafy.bu0305.model.service.HotplaceService;
import com.ssafy.bu0305.model.service.ViewCountService;

import lombok.RequiredArgsConstructor;

/** 회원 핫플레이스 (F105) : 목록·상세는 공개, 등록·수정·삭제·좋아요는 로그인 */
@RestController
@RequestMapping("/api/hotplaces")
@RequiredArgsConstructor
public class HotplaceRestController {

    private final HotplaceService hotplaceService;
    private final ViewCountService viewCountService;

    @GetMapping
    public PageResponse<Hotplace> list(@ModelAttribute HotplaceSearch cond, @LoginMember(required = false) Member login) {
        return hotplaceService.list(cond, login);
    }

    @GetMapping("/{id:\\d+}")
    public Hotplace detail(@PathVariable int id, @LoginMember(required = false) Member login, Viewer viewer) {
        Hotplace h = hotplaceService.get(id, login);
        if (viewCountService.countView(ViewTarget.HOTPLACE, id, viewer)) {
            h.setHit(h.getHit() + 1);
        }
        return h;
    }

    @GetMapping("/{id:\\d+}/nearby")
    public List<Attraction> nearby(@PathVariable int id, @RequestParam(defaultValue = "3") int size) {
        return hotplaceService.nearbyAttractions(id, size);
    }

    /** 사진은 image 파트, 나머지는 폼 필드 */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Integer> create(@LoginMember Member login, @ModelAttribute HotplaceForm form,
            @RequestPart(value = "image", required = false) MultipartFile image) {
        return Map.of("hotplaceId", hotplaceService.create(login, form, image));
    }

    @PutMapping(value = "/{id:\\d+}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Integer> modify(@LoginMember Member login, @PathVariable int id, @ModelAttribute HotplaceForm form,
            @RequestPart(value = "image", required = false) MultipartFile image) {
        hotplaceService.modify(login, id, form, image);
        return Map.of("hotplaceId", id);
    }

    @DeleteMapping("/{id:\\d+}")
    public Map<String, String> remove(@LoginMember Member login, @PathVariable int id) {
        hotplaceService.remove(login, id);
        return Map.of("message", "삭제했어요.");
    }

    @PostMapping("/{id:\\d+}/like")
    public Map<String, Object> like(@LoginMember Member login, @PathVariable int id) {
        return hotplaceService.like(login, id, true);
    }

    @DeleteMapping("/{id:\\d+}/like")
    public Map<String, Object> unlike(@LoginMember Member login, @PathVariable int id) {
        return hotplaceService.like(login, id, false);
    }
}
