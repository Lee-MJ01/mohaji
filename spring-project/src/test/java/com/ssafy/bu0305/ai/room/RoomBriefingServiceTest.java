package com.ssafy.bu0305.ai.room;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;

import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.ai.prompt.Prompts;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.room.RoomAccess;
import com.ssafy.bu0305.room.RoomTasteService;
import com.ssafy.bu0305.room.TripRoomMapper;
import com.ssafy.bu0305.room.dto.ProposalBrief;
import com.ssafy.bu0305.room.dto.RoomMember;
import com.ssafy.bu0305.room.dto.RoomTask;
import com.ssafy.bu0305.room.dto.RoomWish;
import com.ssafy.bu0305.room.dto.TripRoom;
import com.ssafy.bu0305.taste.TasteMatch;
import com.ssafy.bu0305.taste.TasteProfile;

class RoomBriefingServiceTest {

    TripRoomMapper roomMapper = mock(TripRoomMapper.class);
    RoomAccess access = new RoomAccess(roomMapper);
    RoomTasteService roomTasteService = mock(RoomTasteService.class);
    Prompts prompts = new Prompts(new ByteArrayResource(new byte[0]), new ByteArrayResource(new byte[0]),
            new ByteArrayResource(new byte[0]), new ByteArrayResource(new byte[0]));

    TripRoom room;

    @BeforeEach
    void setUp() {
        room = new TripRoom();
        room.setRoomId("r1");
        room.setOwnerId("secret_owner_id");
        room.setTitle("부산 바다 여행");
        room.setTripStart(LocalDate.of(2026, 12, 20));
        room.setTripEnd(LocalDate.of(2026, 12, 22));
        room.setBudgetPerPerson(300_000);

        RoomMember m1 = new RoomMember();
        m1.setRoomId("r1");
        m1.setUserId("secret_owner_id");
        m1.setUserName("민준");
        m1.setRole("OWNER");

        RoomMember m2 = new RoomMember();
        m2.setRoomId("r1");
        m2.setUserId("secret_member_id");
        m2.setUserName("지수");
        m2.setRole("EDITOR");

        when(roomMapper.findRoom("r1")).thenReturn(room);
        when(roomMapper.findMember("r1", "secret_owner_id")).thenReturn(m1);
        when(roomMapper.findMember("r1", "outsider")).thenReturn(null);
        when(roomMapper.listMembers("r1")).thenReturn(List.of(m1, m2));
        when(roomMapper.listAvailability("r1")).thenReturn(List.of());
        when(roomMapper.listProposalBriefs("r1")).thenReturn(List.of(new ProposalBrief(1, "해운대 코스", 3, 2)));

        RoomTask t1 = new RoomTask();
        t1.setTitle("숙소 예약");
        t1.setDone(false);
        when(roomMapper.listTasks("r1")).thenReturn(List.of(t1));

        RoomWish w1 = new RoomWish();
        w1.setWishId(1);
        w1.setTitle("광안리 해수욕장");
        w1.setLikeCount(2);
        when(roomMapper.listWishes("r1", "secret_owner_id")).thenReturn(List.of(w1));

        TasteProfile tp1 = new TasteProfile("secret_owner_id", "느긋한 먹방파", List.of("#여유", "#먹방"),
                Map.of("pace", -80, "active", 0, "nature", 0, "food", 80, "culture", 0, "budget", 0), null, null);
        when(roomTasteService.computeMatchForMembers(any()))
                .thenReturn(TasteMatch.analyze(List.of(new TasteMatch.MemberInput("secret_owner_id", "민준", tp1))));
    }

    @Test
    void nonMember_forbidden403() {
        RoomBriefingService svc = new RoomBriefingService(access, roomMapper, roomTasteService, prompts,
                new AiProperties("", "m", 500, 6, 10), null);

        ApiException ex = assertThrows(ApiException.class, () -> svc.briefing("r1", "outsider"));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("들어갈 수 없는 방이에요.", ex.getMessage());
    }

    @Test
    void withoutAiKey_returnsRuleGreetingAndSafeContextNote() {
        RoomBriefingService svc = new RoomBriefingService(access, roomMapper, roomTasteService, prompts,
                new AiProperties("", "m", 500, 6, 10), null);

        RoomBriefingService.Briefing b = svc.briefing("r1", "secret_owner_id");

        assertThat(b.greeting()).contains("부산 바다 여행 방 상황을 봤어요 👀")
                .contains("12/20~12/22")
                .contains("30만 원")
                .contains("계획안 1개가 있어요");
        assertThat(b.contextNote().length()).isLessThanOrEqualTo(500);
        assertThat(b.contextNote()).contains("부산 바다 여행", "민준", "지수", "해운대 코스", "숙소 예약", "광안리 해수욕장")
                .doesNotContain("secret_owner_id", "secret_member_id");
    }
}
