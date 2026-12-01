package com.ssafy.bu0305.room.ws;

import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Controller;

import lombok.RequiredArgsConstructor;

/** 지금 보고 있는 계획안을 알리는 프레임. 멤버 검사는 RoomChannelInterceptor 에서 끝났다 */
@Controller
@RequiredArgsConstructor
public class PresenceController {

    public record PresenceMessage(Integer viewingProposalId) {
    }

    private final RoomSocketRegistry registry;

    @MessageMapping("/rooms/{roomId}/presence")
    public void presence(@DestinationVariable String roomId, @Payload PresenceMessage message,
            SimpMessageHeaderAccessor headers) {
        registry.setViewing(headers.getSessionId(), roomId, message == null ? null : message.viewingProposalId());
    }
}
