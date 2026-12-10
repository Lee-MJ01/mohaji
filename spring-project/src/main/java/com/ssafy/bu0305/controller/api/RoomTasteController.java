package com.ssafy.bu0305.controller.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.taste.RoomTasteService;

import lombok.RequiredArgsConstructor;

/** 여행방 취향 합의·추천 (방 멤버만) */
@RestController
@RequestMapping("/api/rooms/{id}/taste")
@RequiredArgsConstructor
public class RoomTasteController {

    private final RoomTasteService service;

    @GetMapping
    public RoomTasteService.Summary summary(@LoginMember Member login, @PathVariable String id) {
        return service.summary(id, login.getUserId());
    }

    /** sidoCode=ALL 또는 scope=all 이면 전국, sidoCode 가 없으면 방 찜이 가장 많은 시도 */
    @GetMapping("/recommendations")
    public RoomTasteService.Recommendations recommend(@LoginMember Member login, @PathVariable String id,
            @RequestParam(required = false) String sidoCode, @RequestParam(required = false) String scope,
            @RequestParam(required = false) Integer gugunCode) {
        return service.recommend(id, login.getUserId(), sidoCode, scope, gugunCode);
    }
}
