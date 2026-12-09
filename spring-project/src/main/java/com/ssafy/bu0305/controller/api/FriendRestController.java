package com.ssafy.bu0305.controller.api;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.friend.FriendList;
import com.ssafy.bu0305.friend.FriendSearchItem;
import com.ssafy.bu0305.friend.FriendService;
import com.ssafy.bu0305.friend.FriendSuggestion;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.room.dto.UserIdRequest;

import lombok.RequiredArgsConstructor;

/** 친구 (전부 로그인 필요) */
@RestController
@RequestMapping("/api/friends")
@RequiredArgsConstructor
public class FriendRestController {

    private final FriendService friendService;

    @GetMapping
    public FriendList list(@LoginMember Member login) {
        return friendService.list(login.getUserId());
    }

    @GetMapping("/suggestions")
    public List<FriendSuggestion> suggestions(@LoginMember Member login) {
        return friendService.suggestions(login.getUserId());
    }

    @GetMapping("/search")
    public List<FriendSearchItem> search(@LoginMember Member login, @RequestParam(defaultValue = "") String q) {
        return friendService.search(login.getUserId(), q);
    }

    /** 요청 보내기 (상대가 먼저 보냈으면 바로 친구) */
    @PostMapping("/requests")
    public Map<String, String> request(@LoginMember Member login, @RequestBody UserIdRequest req) {
        String status = friendService.request(login.getUserId(), req.userId());
        return Map.of("status", status,
                "message", "ACCEPTED".equals(status) ? "친구가 됐어요." : "친구 요청을 보냈어요.");
    }

    @PostMapping("/requests/{userId}/accept")
    public Map<String, String> accept(@LoginMember Member login, @PathVariable String userId) {
        friendService.accept(login.getUserId(), userId);
        return Map.of("message", "친구가 됐어요.");
    }

    /** 받은 요청 거절 또는 보낸 요청 취소 */
    @DeleteMapping("/requests/{userId}")
    public Map<String, String> dismiss(@LoginMember Member login, @PathVariable String userId) {
        friendService.dismiss(login.getUserId(), userId);
        return Map.of("message", "요청을 지웠어요.");
    }

    @DeleteMapping("/{userId}")
    public Map<String, String> unfriend(@LoginMember Member login, @PathVariable String userId) {
        friendService.unfriend(login.getUserId(), userId);
        return Map.of("message", "친구를 끊었어요.");
    }
}
