package com.ssafy.bu0305.room;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.room.dto.RoomMember;
import com.ssafy.bu0305.room.dto.RoomWish;
import com.ssafy.bu0305.room.dto.TripRoom;
import com.ssafy.bu0305.room.dto.WishRequest;
import com.ssafy.bu0305.room.event.RoomEventPublisher;

/** D8: 여행방 카카오 장소 찜 단위 테스트 */
@ExtendWith(MockitoExtension.class)
class RoomWishCustomTest {

    @Mock
    TripRoomMapper mapper;
    @Mock
    AttractionMapper attractionMapper;
    @Mock
    RoomAccess access;
    @Mock
    RoomEventPublisher publisher;

    RoomBoardServiceImpl service;
    TripRoom room;

    @BeforeEach
    void setUp() {
        service = new RoomBoardServiceImpl(mapper, attractionMapper, access, publisher);
        room = new TripRoom();
        room.setRoomId("room-1");
        room.setStatus("PLANNING");
    }

    @Test
    void addWish_kakaoPlace_savesAndPublishes() {
        when(access.requireMember("room-1", "u1", true)).thenReturn(room);
        when(access.requirePlanning(room)).thenReturn(room);
        when(mapper.countWishes("room-1")).thenReturn(0);
        when(mapper.countCustomWishColumn()).thenReturn(1);
        RoomMember m = new RoomMember();
        m.setUserId("u1");
        m.setUserName("민수");
        when(mapper.findMember("room-1", "u1")).thenReturn(m);
        doAnswer(inv -> {
            RoomWish w = inv.getArgument(0);
            w.setWishId(55);
            return 1;
        }).when(mapper).insertCustomWish(any(RoomWish.class));

        RoomWish saved = new RoomWish();
        saved.setWishId(55);
        saved.setRoomId("room-1");
        saved.setKakaoPlaceId("123456");
        saved.setTitle("해운대 소문난 암소갈비");
        saved.setAddr1("부산 해운대구");
        saved.setLatitude(35.16);
        saved.setLongitude(129.16);
        saved.setPlaceKind("PLACE");
        when(mapper.findWishExtended(55, "u1")).thenReturn(saved);

        RoomWish res = service.addWish("room-1", "u1",
                new WishRequest(null, "저녁 후보", "123456", "해운대 소문난 암소갈비", "부산 해운대구", 35.16, 129.16, 6, 16, "PLACE"));

        assertEquals(55, res.getWishId());
        assertEquals("123456", res.getKakaoPlaceId());
        verify(mapper).insertCustomWish(any(RoomWish.class));
        verify(publisher).publish(eq("WISH_ADDED"), eq("room-1"), any(), any());
    }

    @Test
    void addWish_kakaoDuplicate_conflict() {
        when(access.requireMember("room-1", "u1", true)).thenReturn(room);
        when(access.requirePlanning(room)).thenReturn(room);
        when(mapper.countWishes("room-1")).thenReturn(0);
        when(mapper.countCustomWishColumn()).thenReturn(1);
        when(mapper.insertCustomWish(any(RoomWish.class))).thenThrow(new DuplicateKeyException("dup"));

        ApiException ex = assertThrows(ApiException.class, () -> service.addWish("room-1", "u1",
                new WishRequest(null, null, "123456", "해운대 식당", null, 35.16, 129.16, 6, null, "PLACE")));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }
}
