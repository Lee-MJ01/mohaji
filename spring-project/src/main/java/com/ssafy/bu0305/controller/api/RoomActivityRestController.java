package com.ssafy.bu0305.controller.api;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.room.RoomBoardService;
import com.ssafy.bu0305.room.RoomChatService;
import com.ssafy.bu0305.room.RoomPlanService;
import com.ssafy.bu0305.room.dto.BudgetRequest;
import com.ssafy.bu0305.room.dto.DateRangeRequest;
import com.ssafy.bu0305.room.dto.MessagePage;
import com.ssafy.bu0305.room.dto.MessageRequest;
import com.ssafy.bu0305.room.dto.MyDatesRequest;
import com.ssafy.bu0305.room.dto.RoomMessage;
import com.ssafy.bu0305.room.dto.RoomTask;
import com.ssafy.bu0305.room.dto.RoomWish;
import com.ssafy.bu0305.room.dto.TaskBatchRequest;
import com.ssafy.bu0305.room.dto.TaskBatchResult;
import com.ssafy.bu0305.room.dto.TaskRequest;
import com.ssafy.bu0305.room.dto.WishRequest;

import lombok.RequiredArgsConstructor;

/** 여행방 안의 활동 : 대화·날짜 맞추기·예산·찜·할 일 (전부 로그인 필요, 권한은 서비스에서 판단) */
@RestController
@RequestMapping("/api/rooms/{id}")
@RequiredArgsConstructor
public class RoomActivityRestController {

    private final RoomChatService chatService;
    private final RoomPlanService planService;
    private final RoomBoardService boardService;

    // ---------- 대화 ----------

    @GetMapping("/messages")
    public MessagePage messages(@LoginMember Member login, @PathVariable String id,
            @RequestParam(required = false) Long before) {
        return chatService.list(id, login.getUserId(), before);
    }

    @PostMapping("/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public RoomMessage send(@LoginMember Member login, @PathVariable String id, @RequestBody MessageRequest req) {
        return chatService.send(id, login.getUserId(), req.content());
    }

    // ---------- 날짜 맞추기·예산 ----------

    @PutMapping("/date-window")
    public Map<String, Object> dateWindow(@LoginMember Member login, @PathVariable String id,
            @RequestBody DateRangeRequest req) {
        return planService.setDateWindow(id, login.getUserId(), req.start(), req.end());
    }

    @PutMapping("/my-dates")
    public Map<String, Object> myDates(@LoginMember Member login, @PathVariable String id,
            @RequestBody MyDatesRequest req) {
        return planService.setMyDates(id, login.getUserId(), req.days());
    }

    @PutMapping("/trip-dates")
    public Map<String, Object> tripDates(@LoginMember Member login, @PathVariable String id,
            @RequestBody DateRangeRequest req) {
        return planService.setTripDates(id, login.getUserId(), req.start(), req.end());
    }

    @PutMapping("/budget")
    public Map<String, Object> budget(@LoginMember Member login, @PathVariable String id,
            @RequestBody BudgetRequest req) {
        return planService.setBudget(id, login.getUserId(), req.budgetPerPerson());
    }

    // ---------- 찜 ----------

    @PostMapping("/wishes")
    @ResponseStatus(HttpStatus.CREATED)
    public RoomWish addWish(@LoginMember Member login, @PathVariable String id, @RequestBody WishRequest req) {
        return boardService.addWish(id, login.getUserId(), req.attractionNo(), req.memo());
    }

    @PatchMapping("/wishes/{wishId}")
    public RoomWish updateWish(@LoginMember Member login, @PathVariable String id, @PathVariable int wishId,
            @RequestBody WishRequest req) {
        return boardService.updateWishMemo(id, login.getUserId(), wishId, req == null ? null : req.memo());
    }

    @DeleteMapping("/wishes/{wishId}")
    public Map<String, String> removeWish(@LoginMember Member login, @PathVariable String id,
            @PathVariable int wishId) {
        boardService.removeWish(id, login.getUserId(), wishId);
        return Map.of("message", "찜을 뺐어요.");
    }

    @PutMapping("/wishes/{wishId}/like")
    public RoomWish like(@LoginMember Member login, @PathVariable String id, @PathVariable int wishId) {
        return boardService.like(id, login.getUserId(), wishId, true);
    }

    @DeleteMapping("/wishes/{wishId}/like")
    public RoomWish unlike(@LoginMember Member login, @PathVariable String id, @PathVariable int wishId) {
        return boardService.like(id, login.getUserId(), wishId, false);
    }

    // ---------- 할 일 ----------

    @PostMapping("/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    public RoomTask addTask(@LoginMember Member login, @PathVariable String id, @RequestBody TaskRequest req) {
        return boardService.addTask(id, login.getUserId(), req.title(), req.assigneeId());
    }

    @PostMapping("/tasks/batch")
    @ResponseStatus(HttpStatus.CREATED)
    public TaskBatchResult addTasksBatch(@LoginMember Member login, @PathVariable String id,
            @RequestBody TaskBatchRequest req) {
        return boardService.addTasksBatch(id, login.getUserId(), req == null ? null : req.titles());
    }

    @PatchMapping("/tasks/{taskId}")
    public RoomTask updateTask(@LoginMember Member login, @PathVariable String id, @PathVariable int taskId,
            @RequestBody TaskRequest req) {
        return boardService.updateTask(id, login.getUserId(), taskId, req);
    }

    @DeleteMapping("/tasks/{taskId}")
    public Map<String, String> removeTask(@LoginMember Member login, @PathVariable String id,
            @PathVariable int taskId) {
        boardService.removeTask(id, login.getUserId(), taskId);
        return Map.of("message", "할 일을 지웠어요.");
    }
}
