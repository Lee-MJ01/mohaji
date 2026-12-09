package com.ssafy.bu0305.bookmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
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
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.Hotplace;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.mapper.HotplaceMapper;

/** 개인 찜 폴더·장소 서비스 단위 테스트 (F7·D8) */
@ExtendWith(MockitoExtension.class)
class BookmarkServiceImplTest {

    @Mock
    BookmarkMapper mapper;
    @Mock
    AttractionMapper attractionMapper;
    @Mock
    HotplaceMapper hotplaceMapper;

    BookmarkServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new BookmarkServiceImpl(mapper, attractionMapper, hotplaceMapper);
    }

    private BookmarkFolder defaultFolder() {
        BookmarkFolder f = new BookmarkFolder();
        f.setFolderId(1);
        f.setUserId("u1");
        f.setName("기본 찜");
        f.setDefault(true);
        return f;
    }

    @Test
    void addBookmark_attraction_autoCreatesDefaultFolderIfMissing() {
        when(mapper.countBookmarks("u1")).thenReturn(0);
        when(mapper.findDefaultFolder("u1")).thenReturn(null);
        doAnswer(inv -> {
            BookmarkFolder f = inv.getArgument(0);
            f.setFolderId(1);
            return 1;
        }).when(mapper).insertFolder(any(BookmarkFolder.class));
        when(mapper.findFolder(1)).thenReturn(defaultFolder());
        when(attractionMapper.selectByNo(58618)).thenReturn(new Attraction());
        doAnswer(inv -> {
            BookmarkItem b = inv.getArgument(0);
            b.setBookmarkId(100);
            return 1;
        }).when(mapper).insertBookmark(any(BookmarkItem.class));
        BookmarkItem saved = new BookmarkItem();
        saved.setBookmarkId(100);
        saved.setTargetType("ATTRACTION");
        saved.setAttractionNo(58618);
        when(mapper.findBookmark(100)).thenReturn(saved);

        BookmarkItem res = service.addBookmark("u1",
                new BookmarkRequest(null, "ATTRACTION", 58618, null, null, null, null, null, null, null, null, null, "바다"));

        assertEquals(100, res.getBookmarkId());
        assertEquals("ATTRACTION", res.getTargetType());
        verify(mapper).insertFolder(any(BookmarkFolder.class));
    }

    @Test
    void addBookmark_hotplaceAndKakao_supported() {
        when(mapper.countBookmarks("u1")).thenReturn(0);
        when(mapper.findDefaultFolder("u1")).thenReturn(defaultFolder());
        when(hotplaceMapper.selectById(7, "u1")).thenReturn(new Hotplace());
        doAnswer(inv -> {
            BookmarkItem b = inv.getArgument(0);
            b.setBookmarkId(201);
            return 1;
        }).when(mapper).insertBookmark(any(BookmarkItem.class));
        BookmarkItem hot = new BookmarkItem();
        hot.setBookmarkId(201);
        hot.setTargetType("HOTPLACE");
        hot.setHotplaceId(7);
        when(mapper.findBookmark(201)).thenReturn(hot);

        BookmarkItem resHot = service.addBookmark("u1",
                new BookmarkRequest(null, null, null, 7, null, null, null, null, null, null, null, null, null));
        assertEquals("HOTPLACE", resHot.getTargetType());

        BookmarkItem kakao = new BookmarkItem();
        kakao.setBookmarkId(202);
        kakao.setTargetType("KAKAO");
        kakao.setKakaoPlaceId("k999");
        doAnswer(inv -> {
            BookmarkItem b = inv.getArgument(0);
            b.setBookmarkId(202);
            return 1;
        }).when(mapper).insertBookmark(any(BookmarkItem.class));
        when(mapper.findBookmark(202)).thenReturn(kakao);

        BookmarkItem resKakao = service.addBookmark("u1",
                new BookmarkRequest(null, "KAKAO", null, null, "k999", "광안리 카페", "부산 수영구", 35.15, 129.11, 6, 14, "PLACE", null));
        assertEquals("KAKAO", resKakao.getTargetType());
        assertEquals("k999", resKakao.getKakaoPlaceId());
    }

    @Test
    void deleteFolder_defaultFolderBlocked() {
        when(mapper.findFolder(1)).thenReturn(defaultFolder());
        ApiException ex = assertThrows(ApiException.class, () -> service.deleteFolder("u1", 1));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    void createFolder_duplicateName_conflict() {
        when(mapper.countFolders("u1")).thenReturn(1);
        when(mapper.insertFolder(any(BookmarkFolder.class))).thenThrow(new DuplicateKeyException("dup"));
        ApiException ex = assertThrows(ApiException.class, () -> service.createFolder("u1", "부산 맛집"));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }
}
