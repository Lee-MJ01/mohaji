package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Hotplace;
import com.ssafy.bu0305.model.dto.HotplaceForm;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.mapper.HotplaceMapper;
import com.ssafy.bu0305.model.mapper.PlanMapper;

@ExtendWith(MockitoExtension.class)
class HotplaceServiceImplTest {

    @Mock
    HotplaceMapper hotplaceMapper;
    @Mock
    AttractionMapper attractionMapper;
    @Mock
    FileStorageService fileStorage;
    @Mock
    PlanMapper planMapper;
    @InjectMocks
    HotplaceServiceImpl service;

    private Member member(String id) {
        Member m = new Member();
        m.setUserId(id);
        m.setRole("USER");
        return m;
    }

    private HotplaceForm form() {
        HotplaceForm f = new HotplaceForm();
        f.setTitle("순천만 노을");
        f.setContentTypeId(12);
        f.setVisitDate(LocalDate.now().minusDays(1));
        f.setLatitude(34.9);
        f.setLongitude(127.5);
        return f;
    }

    private MockMultipartFile image() {
        return new MockMultipartFile("image", "a.jpg", "image/jpeg", new byte[] { 1, 2, 3 });
    }

    private void assertBad(HotplaceForm f, String message) {
        ApiException e = assertThrows(ApiException.class, () -> service.create(member("ssafy"), f, image()));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals(message, e.getMessage());
        verify(fileStorage, never()).saveImage(any(), any());
    }

    @Test
    void 다녀온_날이_미래면_400() {
        HotplaceForm f = form();
        f.setVisitDate(LocalDate.now().plusDays(1));
        assertBad(f, "다녀온 날은 오늘까지만 고를 수 있어요.");
    }

    @Test
    void 대한민국_밖의_좌표는_400() {
        HotplaceForm f = form();
        f.setLatitude(10.0);
        assertBad(f, "대한민국 안의 위치를 골라 주세요.");
    }

    @Test
    void 허용하지_않는_유형은_400() {
        HotplaceForm f = form();
        f.setContentTypeId(99);
        assertBad(f, "장소 유형을 골라 주세요.");
    }

    @Test
    void 새_글은_사진이_필수() {
        ApiException e = assertThrows(ApiException.class, () -> service.create(member("ssafy"), form(), null));
        assertEquals("사진을 골라 주세요.", e.getMessage());
    }

    @Test
    void 타인의_핫플을_수정하면_403_삭제는_작성자만() {
        Hotplace h = new Hotplace();
        h.setHotplaceId(1);
        h.setUserId("ssafy");
        h.setImagePath("/uploads/hotplaces/x.jpg");
        when(hotplaceMapper.selectById(eq(1), isNull())).thenReturn(h);

        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ApiException.class, () -> service.modify(member("traveler1"), 1, form(), null)).getStatus());
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ApiException.class, () -> service.remove(member("traveler1"), 1)).getStatus());
        verify(hotplaceMapper, never()).delete(anyInt());

        service.remove(member("ssafy"), 1);
        verify(hotplaceMapper).delete(1);
        verify(fileStorage).delete("/uploads/hotplaces/x.jpg");
    }

    @Test
    void 사용자_API로는_관리자도_남의_핫플을_못_지운다() {
        Hotplace h = new Hotplace();
        h.setHotplaceId(1);
        h.setUserId("ssafy");
        when(hotplaceMapper.selectById(eq(1), isNull())).thenReturn(h);
        Member admin = member("admin");
        admin.setRole("ADMIN");

        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class, () -> service.remove(admin, 1)).getStatus());
        verify(hotplaceMapper, never()).delete(anyInt());
    }

    @Test
    void 관리자_삭제는_소유자_검사_없이_지우고_사진도_지운다() {
        Hotplace h = new Hotplace();
        h.setHotplaceId(1);
        h.setUserId("ssafy");
        h.setImagePath("/uploads/hotplaces/x.jpg");
        when(hotplaceMapper.selectById(eq(1), isNull())).thenReturn(h);

        assertEquals("ssafy", service.removeByAdmin(1).getUserId());

        verify(hotplaceMapper).delete(1);
        verify(fileStorage).delete("/uploads/hotplaces/x.jpg");
    }

    @Test
    void 관리자_삭제도_없는_핫플은_404() {
        when(hotplaceMapper.selectById(eq(9), isNull())).thenReturn(null);

        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.removeByAdmin(9)).getStatus());
        verify(fileStorage, never()).delete(any());
    }

    /** 여러 명이 동시에 눌러도 교착되지 않도록 좋아요를 넣기 전에 핫플 행을 잠근다 */
    @Test
    void 좋아요는_핫플_행을_잠근_뒤에_넣는다() {
        when(planMapper.lockLikeMember("ssafy")).thenReturn("ssafy");
        when(hotplaceMapper.lockHotplace(3)).thenReturn(3);
        when(hotplaceMapper.insertLike(3, "ssafy")).thenReturn(1);
        service.like(member("ssafy"), 3, true);
        var order = org.mockito.Mockito.inOrder(planMapper, hotplaceMapper);
        order.verify(planMapper).lockLikeMember("ssafy");
        order.verify(hotplaceMapper).lockHotplace(3);
        order.verify(hotplaceMapper).insertLike(3, "ssafy");
        order.verify(hotplaceMapper).adjustLikeCount(3, 1);
    }

    @Test
    void 없는_핫플의_좋아요는_404() {
        when(planMapper.lockLikeMember("ssafy")).thenReturn("ssafy");
        when(hotplaceMapper.lockHotplace(9)).thenReturn(null);
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ApiException.class, () -> service.like(member("ssafy"), 9, true)).getStatus());
    }
}
