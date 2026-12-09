package com.ssafy.bu0305.controller.api;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.bookmark.BookmarkFolder;
import com.ssafy.bu0305.bookmark.BookmarkItem;
import com.ssafy.bu0305.bookmark.BookmarkRequest;
import com.ssafy.bu0305.bookmark.BookmarkService;
import com.ssafy.bu0305.model.dto.Member;

import lombok.RequiredArgsConstructor;

/** 개인 찜 폴더·장소 API (F7·D8, 로그인 전용) */
@RestController
@RequestMapping("/api/bookmarks")
@RequiredArgsConstructor
public class BookmarkRestController {

    private final BookmarkService bookmarkService;

    @GetMapping("/folders")
    public List<BookmarkFolder> folders(@LoginMember Member login) {
        return bookmarkService.listFolders(login.getUserId());
    }

    @PostMapping("/folders")
    @ResponseStatus(HttpStatus.CREATED)
    public BookmarkFolder createFolder(@LoginMember Member login, @RequestBody Map<String, String> body) {
        return bookmarkService.createFolder(login.getUserId(), body == null ? null : body.get("name"));
    }

    @PatchMapping("/folders/{folderId:\\d+}")
    public BookmarkFolder renameFolder(@LoginMember Member login, @PathVariable int folderId,
            @RequestBody Map<String, String> body) {
        return bookmarkService.renameFolder(login.getUserId(), folderId, body == null ? null : body.get("name"));
    }

    @DeleteMapping("/folders/{folderId:\\d+}")
    public Map<String, String> deleteFolder(@LoginMember Member login, @PathVariable int folderId) {
        bookmarkService.deleteFolder(login.getUserId(), folderId);
        return Map.of("message", "찜 폴더를 지웠어요.");
    }

    @GetMapping
    public List<BookmarkItem> list(@LoginMember Member login,
            @RequestParam(required = false) Integer folderId,
            @RequestParam(required = false) String targetType) {
        return bookmarkService.listBookmarks(login.getUserId(), folderId, targetType);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BookmarkItem add(@LoginMember Member login, @RequestBody BookmarkRequest req) {
        return bookmarkService.addBookmark(login.getUserId(), req);
    }

    @PatchMapping("/{bookmarkId:\\d+}")
    public BookmarkItem update(@LoginMember Member login, @PathVariable int bookmarkId,
            @RequestBody Map<String, Object> body) {
        Integer folderId = null;
        boolean setMemo = false;
        String memo = null;
        if (body != null) {
            Object rawFolder = body.get("folderId");
            if (rawFolder instanceof Number n) {
                folderId = n.intValue();
            }
            if (body.containsKey("memo")) {
                setMemo = true;
                memo = body.get("memo") == null ? null : String.valueOf(body.get("memo"));
            }
        }
        return bookmarkService.updateBookmark(login.getUserId(), bookmarkId, folderId, setMemo, memo);
    }

    @DeleteMapping("/{bookmarkId:\\d+}")
    public Map<String, String> remove(@LoginMember Member login, @PathVariable int bookmarkId) {
        bookmarkService.removeBookmark(login.getUserId(), bookmarkId);
        return Map.of("message", "찜을 뺐어요.");
    }
}
