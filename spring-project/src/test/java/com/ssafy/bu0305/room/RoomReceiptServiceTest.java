package com.ssafy.bu0305.room;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.mock.web.MockMultipartFile;

import com.ssafy.bu0305.ai.receipt.ReceiptReader;
import com.ssafy.bu0305.ai.receipt.ReceiptReading;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.service.FileStorageService;
import com.ssafy.bu0305.model.service.FileStorageService.StoredImage;
import com.ssafy.bu0305.util.ImageMetadataStripper.Image;
import com.ssafy.bu0305.room.dto.ReceiptScanResult;

/** 영수증 올리기 서비스: 멤버 확인·이미지 검증·AI 실패 시 사진만 붙기 */
@ExtendWith(MockitoExtension.class)
class RoomReceiptServiceTest {

    @Mock
    RoomAccess access;
    @Mock
    FileStorageService fileStorage;
    @Mock
    ReceiptReader reader;
    private static final String PATH = "/uploads/receipts/room-1/a.png";
    private static final byte[] STRIPPED = { 4, 5, 6 };

    RoomReceiptService service;

    @BeforeEach
    void setUp() {
        var files = new ReceiptFiles(access, mock(TripRoomMapper.class), mock(RoomExpenseMapper.class),
                fileStorage, mock(PlatformTransactionManager.class));
        service = new RoomReceiptService(files, reader);
    }

    private void stubSavedImage() {
        when(fileStorage.saveReceipt(any(), anyString()))
                .thenReturn(new StoredImage(PATH, new Image(STRIPPED, MediaType.IMAGE_PNG)));
    }

    private MockMultipartFile image() {
        return new MockMultipartFile("image", "r.png", "image/png", new byte[] { 1, 2, 3 });
    }

    @Test
    void 멤버가_아니면_403이고_사진을_저장하지_않는다() {
        when(access.requireMember("room-1", "x", true)).thenThrow(ApiException.forbidden(RoomAccess.NOT_ALLOWED));
        ApiException ex = assertThrows(ApiException.class, () -> service.scan("room-1", "x", image()));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        verify(fileStorage, never()).saveReceipt(any(), anyString());
    }

    @Test
    void 이미지가_아니면_400() {
        when(fileStorage.saveReceipt(any(), anyString())).thenThrow(ApiException.badRequest("이미지 파일만 올릴 수 있어요."));
        MockMultipartFile text = new MockMultipartFile("image", "a.txt", "text/plain", "hi".getBytes());
        ApiException ex = assertThrows(ApiException.class, () -> service.scan("room-1", "u1", text));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        verify(reader, never()).read(any(), any());
    }

    @Test
    void 빈_파일은_400() {
        MockMultipartFile empty = new MockMultipartFile("image", "a.png", "image/png", new byte[0]);
        ApiException ex = assertThrows(ApiException.class, () -> service.scan("room-1", "u1", empty));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    void 읽기에_성공하면_채울_값을_돌려준다() {
        stubSavedImage();
        when(reader.read(any(), any())).thenReturn(Optional.of(new ReceiptReading("해운대 횟집", 59000,
                LocalDate.of(2026, 12, 5), "FOOD", List.of(new ReceiptReading.Item("모듬회", 45000)))));

        ReceiptScanResult r = service.scan("room-1", "u1", image());
        assertTrue(r.aiRead());
        assertEquals(PATH, r.receiptPath());
        verify(reader).read(STRIPPED, "image/png");
        assertEquals(59000, r.amount());
        assertEquals("해운대 횟집", r.title());
        assertEquals("FOOD", r.category());
        assertEquals(1, r.items().size());
    }

    @Test
    void 읽기에_실패해도_사진_경로와_안내를_돌려준다() {
        stubSavedImage();
        when(reader.read(any(), any())).thenReturn(Optional.empty());

        ReceiptScanResult r = service.scan("room-1", "u1", image());
        assertFalse(r.aiRead());
        assertEquals(PATH, r.receiptPath());
        assertNull(r.amount());
        assertEquals("영수증을 읽지 못했어요. 금액을 직접 적어 주세요.", r.message());
    }

    @Test
    void 금액만_못_읽으면_AI가_채웠다고_하지_않는다() {
        stubSavedImage();
        when(reader.read(any(), any())).thenReturn(Optional.of(new ReceiptReading("카페", null, null, "ETC", List.of())));

        ReceiptScanResult r = service.scan("room-1", "u1", image());
        assertFalse(r.aiRead());
        assertEquals("카페", r.storeName());
        assertNull(r.amount());
    }
}
