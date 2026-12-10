package com.ssafy.bu0305.controller.api;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.room.RoomPermissionService;
import com.ssafy.bu0305.room.dto.NudgeRequest;
import com.ssafy.bu0305.room.dto.RoomPermissionRequest;

import lombok.RequiredArgsConstructor;

/** 여행방 공동 방장 권한 요청·해제 및 재촉하기 */
@RestController
@RequestMapping("/api/rooms/{id}")
@RequiredArgsConstructor
public class RoomPermissionController {

    private final RoomPermissionService permissionService;

    @PostMapping("/permission-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public RoomPermissionRequest requestPermission(@LoginMember Member login, @PathVariable String id) {
        return permissionService.requestPermission(id, login.getUserId());
    }

    @GetMapping("/permission-requests")
    public List<RoomPermissionRequest> listPending(@LoginMember Member login, @PathVariable String id) {
        return permissionService.listPendingRequests(id, login.getUserId());
    }

    @GetMapping("/permission-requests/me")
    public Map<String, Boolean> myPending(@LoginMember Member login, @PathVariable String id) {
        return Map.of("pending", permissionService.hasPendingRequest(id, login.getUserId()));
    }

    @PostMapping("/permission-requests/{rid}/approve")
    public Map<String, Object> approve(@LoginMember Member login, @PathVariable String id, @PathVariable long rid) {
        return permissionService.approveRequest(id, login.getUserId(), rid);
    }

    @PostMapping("/permission-requests/{rid}/reject")
    public Map<String, Object> reject(@LoginMember Member login, @PathVariable String id, @PathVariable long rid) {
        return permissionService.rejectRequest(id, login.getUserId(), rid);
    }

    @PostMapping("/managers/{userId}")
    public Map<String, Object> appointManager(@LoginMember Member login, @PathVariable String id,
            @PathVariable String userId) {
        return permissionService.appointManager(id, login.getUserId(), userId);
    }

    @DeleteMapping("/managers/{userId}")
    public Map<String, Object> revokeManager(@LoginMember Member login, @PathVariable String id,
            @PathVariable String userId) {
        return permissionService.revokeManager(id, login.getUserId(), userId);
    }

    @PostMapping("/nudges")
    public Map<String, Object> nudge(@LoginMember Member login, @PathVariable String id,
            @RequestBody(required = false) NudgeRequest req) {
        permissionService.nudge(id, login.getUserId(), req == null ? null : req.topic());
        return Map.of("message", "방장님께 살짝 재촉했어요!", "cooldownSeconds", 1800L);
    }

    @GetMapping("/nudges/cooldown")
    public Map<String, Long> nudgeCooldowns(@LoginMember Member login, @PathVariable String id) {
        return permissionService.nudgeCooldowns(id, login.getUserId());
    }

}
