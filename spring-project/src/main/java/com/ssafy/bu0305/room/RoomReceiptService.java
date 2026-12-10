package com.ssafy.bu0305.room;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.ssafy.bu0305.ai.receipt.ReceiptReader;
import com.ssafy.bu0305.ai.receipt.ReceiptReading;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.service.FileStorageService;
import com.ssafy.bu0305.room.dto.ReceiptScanResult;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** 정산 탭 영수증 올리기: 사진 저장 후 AI 로 금액·날짜·상호를 읽어 돌려준다 (읽기에 실패해도 사진은 붙는다) */
@Slf4j
@Service
@RequiredArgsConstructor
public class RoomReceiptService {

    static final String CATEGORY = "receipts";
    static final String READ_FAIL_MESSAGE = "영수증을 읽지 못했어요. 금액을 직접 적어 주세요.";
    static final String READ_OK_MESSAGE = "영수증을 읽어서 채웠어요. 맞는지 확인해 주세요.";

    private final RoomAccess access;
    private final FileStorageService fileStorage;
    private final ReceiptReader reader;

    /** 지출 등록과 같은 규칙(방 멤버)으로 허용한다. 확정된 방에서도 정산은 계속되기 때문이다 */
    public ReceiptScanResult scan(String roomId, String userId, MultipartFile image) {
        access.requireMember(roomId, userId);
        if (image == null || image.isEmpty()) {
            throw ApiException.badRequest("영수증 사진을 골라 주세요.");
        }
        byte[] bytes;
        try {
            bytes = image.getBytes();
        } catch (IOException e) {
            throw ApiException.badRequest("사진을 읽지 못했어요. 다른 사진으로 해 주세요.");
        }
        // 이미지 검증(확장자·형식·내용)은 저장소가 한다 — 이미지가 아니면 여기서 400
        String path = fileStorage.saveImage(image, CATEGORY);

        Optional<ReceiptReading> read = reader.read(bytes, image.getContentType());
        if (read.isEmpty() || read.get().amount() == null) {
            return failure(path, read.orElse(null));
        }
        return success(path, read.get());
    }

    static ReceiptScanResult success(String path, ReceiptReading r) {
        String title = r.storeName() != null ? r.storeName() : "영수증 지출";
        List<ReceiptScanResult.Item> items = r.items().stream()
                .map(i -> new ReceiptScanResult.Item(i.name(), i.amount())).toList();
        return new ReceiptScanResult(path, true, r.storeName(), title, r.amount(), r.spentDate(), r.category(),
                items, READ_OK_MESSAGE);
    }

    /** 금액을 못 읽었으면 AI 가 채웠다고 하지 않는다. 상호·날짜만 읽혔다면 그것만 실어 보낸다 */
    static ReceiptScanResult failure(String path, ReceiptReading partial) {
        String store = partial == null ? null : partial.storeName();
        return new ReceiptScanResult(path, false, store, store, null, partial == null ? null : partial.spentDate(),
                partial == null ? null : partial.category(), List.of(), READ_FAIL_MESSAGE);
    }
}
