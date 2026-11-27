package com.ssafy.bu0305.controller.api;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.Viewer;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.ViewTarget;
import com.ssafy.bu0305.model.service.ViewCountService;

import lombok.RequiredArgsConstructor;

/** 참여 조회수 : 상세 화면을 10초 이상 본 프런트가 한 번 보낸다. 셌든 안 셌든 204 */
@RestController
@RequestMapping("/api/views")
@RequiredArgsConstructor
public class ViewRestController {

    private final ViewCountService viewCountService;

    @PostMapping("/{target}/{id:\\d+}/engaged")
    public ResponseEntity<Void> engaged(@PathVariable String target, @PathVariable int id, Viewer viewer) {
        ViewTarget t = ViewTarget.fromPath(target)
                .orElseThrow(() -> ApiException.notFound("조회수를 세지 않는 대상이에요."));
        viewCountService.countEngaged(t, id, viewer);
        return ResponseEntity.noContent().build();
    }
}
