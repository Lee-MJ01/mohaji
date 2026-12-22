package com.ssafy.bu0305.room.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.friend.FriendService;
import com.ssafy.bu0305.room.ReceiptFiles;
import com.ssafy.bu0305.room.RoomAccess;
import com.ssafy.bu0305.room.RoomChatService;
import com.ssafy.bu0305.room.RoomPresence;
import com.ssafy.bu0305.room.RoomServiceImpl;
import com.ssafy.bu0305.room.TripRoomMapper;
import com.ssafy.bu0305.room.dto.RoomMember;
import com.ssafy.bu0305.room.dto.TripRoom;
import com.ssafy.bu0305.room.ws.RoomSocketRegistry;

class RoomRemovalPrivacyTest {

    private final TripRoomMapper mapper = mock(TripRoomMapper.class);
    private final RoomEventPublisher publisher = mock(RoomEventPublisher.class);
    private final RoomServiceImpl service = new RoomServiceImpl(mapper, new RoomAccess(mapper), publisher,
            mock(RoomChatService.class), mock(RoomPresence.class), mock(FriendService.class), mock(ReceiptFiles.class));

    private TripRoom room() {
        TripRoom room = new TripRoom();
        room.setRoomId("room");
        room.setOwnerId("owner");
        room.setInviteToken("old");
        when(mapper.findRoomForUpdate("room")).thenReturn(room);
        when(mapper.findRoomByTokenForUpdate(any()))
                .thenAnswer(call -> room.getInviteToken().equals(call.getArgument(0)) ? room : null);
        when(mapper.findMember("room", "owner")).thenReturn(member("owner", "OWNER"));
        when(mapper.findMember("room", "manager")).thenReturn(member("manager", "MANAGER"));
        when(mapper.findMember("room", "target")).thenReturn(member("target", "EDITOR"));
        doAnswer(call -> {
            room.setInviteToken(call.getArgument(1));
            return 1;
        }).when(mapper).updateInviteToken(eq("room"), any());
        return room;
    }

    private RoomMember member(String userId, String role) {
        RoomMember member = new RoomMember();
        member.setUserId(userId);
        member.setUserName(userId);
        member.setRole(role);
        return member;
    }

    @Test
    void 공동_방장이_강퇴하면_이전_링크로_입장할_수_없다() {
        TripRoom room = room();
        service.removeMember("room", "manager", "target");

        var token = ArgumentCaptor.forClass(String.class);
        var order = inOrder(mapper, publisher);
        order.verify(mapper).deleteMember("room", "target");
        order.verify(publisher).publish(eq("MEMBER_KICKED"), eq("room"), any(), eq(Map.of("userId", "target")));
        order.verify(mapper).updateInviteToken(eq("room"), token.capture());
        order.verify(publisher).publish(eq("INVITE_RESET"), eq("room"), any(), eq(Map.of("inviteToken", token.getValue())));
        assertNotEquals("old", room.getInviteToken());
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class, () -> service.join("old", "target")).getStatus());
    }

    @Test
    void 스스로_나가면_초대_링크를_유지한다() {
        TripRoom room = room();
        service.removeMember("room", "target", "target");

        assertEquals("old", room.getInviteToken());
        verify(mapper, never()).updateInviteToken(any(), any());
        verify(publisher, never()).publish(eq("INVITE_RESET"), any(), any(), any());
    }

    @Test
    void 마지막_방장이_나갈_때도_퇴장_이벤트가_방_삭제_이벤트보다_먼저다() {
        room();
        when(mapper.countMembers("room")).thenReturn(1);

        service.removeMember("room", "owner", "owner");

        var order = inOrder(publisher);
        order.verify(publisher).publish(eq("MEMBER_LEFT"), eq("room"), any(), eq(Map.of("userId", "owner")));
        order.verify(publisher).publish(eq("ROOM_DELETED"), eq("room"), any(), eq(Map.of()));
    }

    @Test
    void 퇴장과_강퇴_이벤트는_대상_소켓을_끊은_뒤에_전송한다() {
        for (String type : new String[] { "MEMBER_LEFT", "MEMBER_KICKED" }) {
            var template = mock(SimpMessagingTemplate.class);
            var sockets = mock(RoomSocketRegistry.class);
            var event = new RoomEvent(type, "room", null, Map.of("userId", "target"), null);
            new RoomEventRelay(template, sockets, mapper).relay(event);

            var order = inOrder(sockets, template);
            order.verify(sockets).closeUserInRoom("target", "room");
            order.verify(template).convertAndSend("/topic/rooms/room", event);
        }
    }
}
