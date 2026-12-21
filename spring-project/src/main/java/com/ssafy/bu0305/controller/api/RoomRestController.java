package com.ssafy.bu0305.controller.api;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.room.RoomService;
import com.ssafy.bu0305.room.dto.JoinPreview;
import com.ssafy.bu0305.room.dto.MemberInfo;
import com.ssafy.bu0305.room.dto.RoomSnapshot;
import com.ssafy.bu0305.room.dto.RoomSummary;
import com.ssafy.bu0305.room.dto.TitleRequest;
import com.ssafy.bu0305.room.dto.UserIdRequest;

import lombok.RequiredArgsConstructor;

/** 여행방 : 방·멤버·초대 (초대 미리보기 GET을 제외한 모든 여행방 API는 로그인 필수, 권한은 서비스에서 판단) */
@RestController
@RequestMapping("/api/rooms")
@RequiredArgsConstructor
public class RoomRestController {

    private final RoomService roomService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RoomSnapshot create(@LoginMember Member login, @RequestBody TitleRequest req) {
        return roomService.create(login.getUserId(), req.title());
    }

    @GetMapping
    public List<RoomSummary> mine(@LoginMember Member login) {
        return roomService.myRooms(login.getUserId());
    }

    @GetMapping("/{id}")
    public RoomSnapshot snapshot(@LoginMember Member login, @PathVariable String id) {
        return roomService.snapshot(id, login.getUserId());
    }

    @PatchMapping("/{id}")
    public Map<String, String> rename(@LoginMember Member login, @PathVariable String id,
            @RequestBody TitleRequest req) {
        roomService.rename(id, login.getUserId(), req.title());
        return Map.of("message", "방 이름을 바꿨어요.");
    }

    @DeleteMapping("/{id}")
    public Map<String, String> remove(@LoginMember Member login, @PathVariable String id) {
        roomService.delete(id, login.getUserId());
        return Map.of("message", "방을 삭제했어요.");
    }

    @PostMapping("/{id}/invite-token")
    public Map<String, String> resetInviteToken(@LoginMember Member login, @PathVariable String id) {
        return Map.of("inviteToken", roomService.resetInviteToken(id, login.getUserId()));
    }

    @GetMapping("/join/{token}")
    public JoinPreview preview(@LoginMember(required = false) Member login, @PathVariable String token) {
        return roomService.preview(token, login == null ? null : login.getUserId());
    }

    @PostMapping("/join/{token}")
    public Map<String, String> join(@LoginMember Member login, @PathVariable String token) {
        return Map.of("roomId", roomService.join(token, login.getUserId()));
    }

    /** 본인이면 나가기, 남이면 방장의 내보내기 */
    /** 친구를 링크 없이 바로 넣기 */
    @PostMapping("/{id}/members")
    public MemberInfo addFriend(@LoginMember Member login, @PathVariable String id, @RequestBody UserIdRequest req) {
        return roomService.addFriend(id, login.getUserId(), req.userId());
    }

    @DeleteMapping("/{id}/members/{userId}")
    public Map<String, String> removeMember(@LoginMember Member login, @PathVariable String id,
            @PathVariable String userId) {
        roomService.removeMember(id, login.getUserId(), userId);
        return Map.of("message", login.getUserId().equals(userId) ? "방에서 나왔어요." : "멤버를 내보냈어요.");
    }

    @PostMapping("/{id}/owner")
    public Map<String, String> transferOwner(@LoginMember Member login, @PathVariable String id,
            @RequestBody UserIdRequest req) {
        roomService.transferOwner(id, login.getUserId(), req.userId());
        return Map.of("message", "방장을 넘겼어요.");
    }
}
