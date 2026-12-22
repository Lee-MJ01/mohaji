package com.ssafy.bu0305.controller.api;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.room.ReceiptFiles;
import com.ssafy.bu0305.room.RoomExpenseService;
import com.ssafy.bu0305.room.RoomReceiptService;
import com.ssafy.bu0305.room.dto.ExpenseRequest;
import com.ssafy.bu0305.room.dto.ReceiptScanResult;
import com.ssafy.bu0305.room.dto.RoomExpense;
import com.ssafy.bu0305.room.dto.RoomExpenseSummary;

import lombok.RequiredArgsConstructor;

/** 여행방 지출 기록·정산 API (F2, 로그인·방 멤버 전용) */
@RestController
@RequestMapping("/api/rooms/{id}/expenses")
@RequiredArgsConstructor
public class RoomExpenseRestController {

    private final RoomExpenseService expenseService;
    private final RoomReceiptService receiptService;
    private final ReceiptFiles receiptFiles;

    @GetMapping("/receipt-image")
    public ResponseEntity<byte[]> receiptImage(@LoginMember(required = false) Member login, @PathVariable String id,
            @RequestParam(required = false) String path) {
        var image = receiptFiles.read(id, login == null ? null : login.getUserId(), path)
                .orElseThrow(() -> ApiException.notFound("영수증 사진을 찾을 수 없어요."));
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .contentType(image.contentType()).body(image.bytes());
    }

    @GetMapping
    public RoomExpenseSummary summary(@LoginMember Member login, @PathVariable String id) {
        return expenseService.summary(id, login.getUserId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RoomExpense add(@LoginMember Member login, @PathVariable String id, @RequestBody ExpenseRequest req) {
        return expenseService.add(id, login.getUserId(), req);
    }

    /** 영수증 사진을 올리면 저장하고, AI가 읽은 금액·날짜·상호를 돌려준다 (읽지 못해도 사진 경로는 돌려준다) */
    @PostMapping(value = "/receipt-scan", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ReceiptScanResult scanReceipt(@LoginMember Member login, @PathVariable String id,
            @RequestPart("image") MultipartFile image) {
        return receiptService.scan(id, login.getUserId(), image);
    }

    @PatchMapping("/{expenseId:\\d+}")
    public RoomExpense update(@LoginMember Member login, @PathVariable String id,
            @PathVariable int expenseId, @RequestBody ExpenseRequest req) {
        return expenseService.update(id, login.getUserId(), expenseId, req);
    }

    @DeleteMapping("/{expenseId:\\d+}")
    public Map<String, String> remove(@LoginMember Member login, @PathVariable String id,
            @PathVariable int expenseId) {
        expenseService.remove(id, login.getUserId(), expenseId);
        return Map.of("message", "지출 기록을 지웠어요.");
    }
}
