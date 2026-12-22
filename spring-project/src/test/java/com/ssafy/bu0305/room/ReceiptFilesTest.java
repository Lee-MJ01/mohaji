package com.ssafy.bu0305.room;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.service.FileStorageService;
import com.ssafy.bu0305.room.dto.RoomMember;
import com.ssafy.bu0305.util.ImageMetadataStripper.Image;

class ReceiptFilesTest {

    private static final String ROOM = "room-1";
    private static final String SCOPED = "/uploads/receipts/room-1/a.png";
    private static final String LEGACY = "/uploads/receipts/2026/12/old.png";

    private final TripRoomMapper rooms = mock(TripRoomMapper.class);
    private final RoomExpenseMapper expenses = mock(RoomExpenseMapper.class);
    private final FileStorageService storage = mock(FileStorageService.class);
    private final ReceiptFiles files = new ReceiptFiles(new RoomAccess(rooms), rooms, expenses, storage,
            mock(PlatformTransactionManager.class));

    @Test
    void 방_멤버에게만_방_사진과_그_방에_붙은_예전_사진을_돌려준다() {
        when(rooms.findMember(ROOM, "member")).thenReturn(new RoomMember());
        Image image = new Image(new byte[] { 1 }, MediaType.IMAGE_PNG);
        when(storage.readReceipt(SCOPED)).thenReturn(Optional.of(image));
        when(storage.readReceipt(LEGACY)).thenReturn(Optional.of(image));

        assertThat(files.read(ROOM, null, SCOPED)).isEmpty();
        assertThat(files.read(ROOM, "other", SCOPED)).isEmpty();
        assertThat(files.read(ROOM, "member", "/uploads/receipts/room-2/a.png")).isEmpty();
        assertThat(files.read(ROOM, "member", "/uploads/receipts/room-1/%2e%2e/a.png")).isEmpty();
        assertThat(files.read(ROOM, "member", SCOPED)).contains(image);
        assertThat(files.read(ROOM, "member", LEGACY)).isEmpty();
        when(expenses.hasReceiptInRoom(ROOM, LEGACY)).thenReturn(true);
        assertThat(files.read(ROOM, "member", LEGACY)).contains(image);
    }

    @Test
    void 예전_경로는_이미_붙어_있는_지출에서만_유지할_수_있다() {
        assertThat(files.validateAttachment(LEGACY, ROOM, LEGACY)).isEqualTo(LEGACY);
        assertThrows(ApiException.class, () -> files.validateAttachment(LEGACY, ROOM, null));
        assertThrows(ApiException.class, () -> files.validateAttachment(SCOPED, ROOM, null));
        when(storage.receiptExists(SCOPED)).thenReturn(true);
        assertThat(files.validateAttachment(SCOPED, ROOM, null)).isEqualTo(SCOPED);
    }

    @Test
    void 방_삭제가_커밋되면_다른_지출이_참조하지_않는_파일을_정리한다() {
        when(expenses.listReceiptPaths(ROOM)).thenReturn(List.of(LEGACY));
        when(storage.listRoomReceipts(ROOM)).thenReturn(List.of(SCOPED));
        when(expenses.hasReceipt(LEGACY)).thenReturn(true);

        TransactionSynchronizationManager.initSynchronization();
        try {
            files.deleteRoomAfterCommit(ROOM);
            verify(storage, never()).delete(SCOPED);
            TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        verify(storage, never()).delete(LEGACY);
        verify(storage).delete(SCOPED);
    }
}
