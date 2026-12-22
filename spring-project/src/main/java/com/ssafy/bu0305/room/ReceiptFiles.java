package com.ssafy.bu0305.room;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.service.FileStorageService;
import com.ssafy.bu0305.model.service.FileStorageService.StoredImage;
import com.ssafy.bu0305.util.ImageMetadataStripper.Image;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class ReceiptFiles {

    private final RoomAccess access;
    private final TripRoomMapper rooms;
    private final RoomExpenseMapper expenses;
    private final FileStorageService storage;
    private final TransactionTemplate cleanup;

    public ReceiptFiles(RoomAccess access, TripRoomMapper rooms, RoomExpenseMapper expenses,
            FileStorageService storage, PlatformTransactionManager transactionManager) {
        this.access = access;
        this.rooms = rooms;
        this.expenses = expenses;
        this.storage = storage;
        cleanup = new TransactionTemplate(transactionManager);
        cleanup.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional
    public StoredImage store(String roomId, String userId, MultipartFile image) {
        access.requireMember(roomId, userId, true);
        if (image == null || image.isEmpty()) {
            throw ApiException.badRequest("영수증 사진을 골라 주세요.");
        }
        return storage.saveReceipt(image, roomId);
    }

    @Transactional(readOnly = true)
    public Optional<Image> read(String roomId, String userId, String path) {
        if (userId == null || !ReceiptPaths.valid(path)) {
            return Optional.empty();
        }
        if (rooms.findMember(roomId, userId) == null) {
            return Optional.empty();
        }
        if (!ReceiptPaths.inRoom(path, roomId)
                && !(ReceiptPaths.legacy(path) && expenses.hasReceiptInRoom(roomId, path))) {
            return Optional.empty();
        }
        return storage.readReceipt(path);
    }

    public String validateAttachment(String path, String roomId, String existing) {
        if (path == null || path.isBlank()) {
            return null;
        }
        String clean = path.trim();
        if (clean.equals(existing) && (ReceiptPaths.legacy(clean) || ReceiptPaths.inRoom(clean, roomId))) {
            return clean;
        }
        if (!ReceiptPaths.inRoom(clean, roomId) || !storage.receiptExists(clean)) {
            throw ApiException.badRequest("영수증 사진을 다시 올려 주세요.");
        }
        return clean;
    }

    public void deleteUnused(String roomId, String path) {
        if (ReceiptPaths.inRoom(path, roomId) || ReceiptPaths.legacy(path)) {
            afterCommit(() -> {
                // 지출 등록·변경과 같은 방 행 잠금 아래 참조를 다시 확인한다.
                rooms.findRoomForUpdate(roomId);
                deleteIfUnreferenced(path);
            });
        }
    }

    public void deleteRoomAfterCommit(String roomId) {
        List<String> legacyPaths = expenses.listReceiptPaths(roomId).stream().filter(ReceiptPaths::legacy).toList();
        afterCommit(() -> {
            var paths = new LinkedHashSet<>(legacyPaths);
            paths.addAll(storage.listRoomReceipts(roomId));
            paths.forEach(this::deleteIfUnreferenced);
        });
    }

    private void deleteIfUnreferenced(String path) {
        if (!expenses.hasReceipt(path)) {
            storage.delete(path);
        }
    }

    private void afterCommit(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    cleanup.executeWithoutResult(status -> action.run());
                } catch (RuntimeException e) {
                    log.warn("영수증 정리 실패: {}", e.getClass().getSimpleName());
                }
            }
        });
    }
}
