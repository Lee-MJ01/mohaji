package com.ssafy.bu0305.bookmark;

import java.util.List;

/** 개인 찜 폴더·장소 서비스 (F7·D8) */
public interface BookmarkService {

    List<BookmarkFolder> listFolders(String userId);

    BookmarkFolder createFolder(String userId, String name);

    BookmarkFolder renameFolder(String userId, int folderId, String name);

    void deleteFolder(String userId, int folderId);

    List<BookmarkItem> listBookmarks(String userId, Integer folderId, String targetType);

    BookmarkItem addBookmark(String userId, BookmarkRequest request);

    BookmarkItem updateBookmark(String userId, int bookmarkId, Integer folderId, boolean setMemo, String memo);

    void removeBookmark(String userId, int bookmarkId);
}
