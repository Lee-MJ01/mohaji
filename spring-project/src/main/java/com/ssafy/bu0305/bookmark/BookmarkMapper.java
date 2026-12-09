package com.ssafy.bu0305.bookmark;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 개인 찜 폴더·항목 매퍼 (F7) */
@Mapper
public interface BookmarkMapper {

    List<BookmarkFolder> listFolders(@Param("userId") String userId);

    BookmarkFolder findFolder(@Param("folderId") int folderId);

    BookmarkFolder findDefaultFolder(@Param("userId") String userId);

    int countFolders(@Param("userId") String userId);

    int insertFolder(BookmarkFolder folder);

    int updateFolderName(@Param("folderId") int folderId, @Param("name") String name);

    int deleteFolder(@Param("folderId") int folderId);

    List<BookmarkItem> listBookmarks(@Param("userId") String userId,
            @Param("folderId") Integer folderId,
            @Param("targetType") String targetType);

    BookmarkItem findBookmark(@Param("bookmarkId") int bookmarkId);

    int countBookmarks(@Param("userId") String userId);

    int insertBookmark(BookmarkItem item);

    int updateBookmark(@Param("bookmarkId") int bookmarkId,
            @Param("folderId") Integer folderId,
            @Param("setMemo") boolean setMemo,
            @Param("memo") String memo);

    int deleteBookmark(@Param("bookmarkId") int bookmarkId);
}
