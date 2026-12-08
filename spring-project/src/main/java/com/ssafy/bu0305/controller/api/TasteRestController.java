package com.ssafy.bu0305.controller.api;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.taste.TasteProfile;
import com.ssafy.bu0305.taste.TasteService;

import lombok.RequiredArgsConstructor;

/** 여행 취향 밸런스 게임 (질문과 미리보기는 누구나, 저장은 로그인) */
@RestController
@RequestMapping("/api/taste")
@RequiredArgsConstructor
public class TasteRestController {

    private final TasteService tasteService;

    public record AnswersRequest(String answers) {
    }

    @GetMapping("/questions")
    public Map<String, Object> questions() {
        return tasteService.questions();
    }

    @PostMapping("/preview")
    public TasteProfile preview(@RequestBody AnswersRequest req) {
        return tasteService.preview(req.answers());
    }

    /** 아직 안 했으면 204 */
    @GetMapping("/me")
    public ResponseEntity<TasteProfile> mine(@LoginMember Member login) {
        TasteProfile p = tasteService.mine(login.getUserId());
        return p == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(p);
    }

    @PutMapping("/me")
    public TasteProfile save(@LoginMember Member login, @RequestBody AnswersRequest req) {
        return tasteService.save(login.getUserId(), req.answers());
    }

    @DeleteMapping("/me")
    public Map<String, String> reset(@LoginMember Member login) {
        tasteService.reset(login.getUserId());
        return Map.of("message", "취향 결과를 지웠어요.");
    }
}
