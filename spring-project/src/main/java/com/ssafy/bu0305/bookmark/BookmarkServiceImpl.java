package com.ssafy.bu0305.bookmark;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.mapper.HotplaceMapper;

import lombok.RequiredArgsConstructor;

/** 개인 찜 폴더·장소 서비스 구현 (F7·D8) */
@Service
@RequiredArgsConstructor
@Transactional
public class BookmarkServiceImpl implements BookmarkService {

    static final String DEFAULT_FOLDER_NAME = "기본 찜";
    static final int MAX_FOLDERS = 20;
    static final int MAX_FOLDER_NAME = 40;
    static final int MAX_BOOKMARKS = 200;
    static final int MAX_MEMO = 100;
    private static final Set<String> TYPES = Set.of("ATTRACTION", "HOTPLACE", "KAKAO");

    private final BookmarkMapper mapper;
    private final AttractionMapper attractionMapper;
    private final HotplaceMapper hotplaceMapper;

    @Override
    public List<BookmarkFolder> listFolders(String userId) {
        ensureDefaultFolder(userId);
        return mapper.listFolders(userId);
    }

    @Override
    public BookmarkFolder createFolder(String userId, String name) {
        String clean = cleanFolderName(name);
        if (mapper.countFolders(userId) >= MAX_FOLDERS) {
            throw ApiException.conflict("찜 폴더는 " + MAX_FOLDERS + "개까지 만들 수 있어요.");
        }
        BookmarkFolder f = new BookmarkFolder();
        f.setUserId(userId);
        f.setName(clean);
        f.setDefault(false);
        try {
            mapper.insertFolder(f);
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("이미 같은 이름의 폴더가 있어요.");
        }
        return mapper.findFolder(f.getFolderId());
    }

    @Override
    public BookmarkFolder renameFolder(String userId, int folderId, String name) {
        BookmarkFolder existing = requireOwnedFolder(userId, folderId);
        String clean = cleanFolderName(name);
        if (clean.equals(existing.getName())) {
            return existing;
        }
        try {
            mapper.updateFolderName(folderId, clean);
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("이미 같은 이름의 폴더가 있어요.");
        }
        return mapper.findFolder(folderId);
    }

    @Override
    public void deleteFolder(String userId, int folderId) {
        BookmarkFolder existing = requireOwnedFolder(userId, folderId);
        if (existing.isDefault()) {
            throw ApiException.badRequest("기본 찜 폴더는 지울 수 없어요.");
        }
        mapper.deleteFolder(folderId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookmarkItem> listBookmarks(String userId, Integer folderId, String targetType) {
        if (folderId != null) {
            requireOwnedFolder(userId, folderId);
        }
        String type = normalizeTypeOrNull(targetType);
        return mapper.listBookmarks(userId, folderId, type);
    }

    @Override
    public BookmarkItem addBookmark(String userId, BookmarkRequest req) {
        if (req == null) {
            throw ApiException.badRequest("찜할 장소 정보를 확인해 주세요.");
        }
        if (mapper.countBookmarks(userId) >= MAX_BOOKMARKS) {
            throw ApiException.conflict("개인 찜은 " + MAX_BOOKMARKS + "곳까지 담을 수 있어요.");
        }
        BookmarkFolder folder = req.folderId() != null
                ? requireOwnedFolder(userId, req.folderId())
                : ensureDefaultFolder(userId);

        String memo = cleanMemo(req.memo());
        String type = inferType(req);

        BookmarkItem item = new BookmarkItem();
        item.setFolderId(folder.getFolderId());
        item.setUserId(userId);
        item.setTargetType(type);
        item.setMemo(memo);

        switch (type) {
            case "ATTRACTION" -> {
                if (req.attractionNo() == null) {
                    throw ApiException.badRequest("관광지를 골라 주세요.");
                }
                if (attractionMapper.selectByNo(req.attractionNo()) == null) {
                    throw ApiException.notFound("관광지를 찾을 수 없어요.");
                }
                item.setAttractionNo(req.attractionNo());
            }
            case "HOTPLACE" -> {
                if (req.hotplaceId() == null) {
                    throw ApiException.badRequest("핫플레이스를 골라 주세요.");
                }
                if (hotplaceMapper.selectById(req.hotplaceId(), userId) == null) {
                    throw ApiException.notFound("핫플레이스를 찾을 수 없어요.");
                }
                item.setHotplaceId(req.hotplaceId());
            }
            case "KAKAO" -> {
                String kakaoId = req.kakaoPlaceId() == null ? "" : req.kakaoPlaceId().trim();
                String placeName = req.placeName() == null ? "" : req.placeName().trim();
                if (kakaoId.isEmpty() || kakaoId.length() > 30) {
                    throw ApiException.badRequest("장소 정보를 다시 확인해 주세요.");
                }
                if (placeName.isEmpty() || placeName.length() > 100) {
                    throw ApiException.badRequest("장소 이름은 1~100자로 입력해 주세요.");
                }
                String addr = req.placeAddr() == null || req.placeAddr().isBlank() ? null : req.placeAddr().trim();
                if (addr != null && addr.length() > 200) {
                    addr = addr.substring(0, 200);
                }
                item.setKakaoPlaceId(kakaoId);
                item.setTitle(placeName);
                item.setAddr(addr);
                item.setLat(req.placeLat());
                item.setLng(req.placeLng());
                item.setSidoCode(req.placeSido());
                item.setGugunCode(req.placeGugun());
                item.setPlaceKind("HOTEL".equalsIgnoreCase(req.placeKind()) ? "HOTEL" : "PLACE");
            }
            default -> throw ApiException.badRequest("찜할 장소 유형을 확인해 주세요.");
        }

        try {
            mapper.insertBookmark(item);
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("이미 이 폴더에 담아 둔 장소예요.");
        }
        return mapper.findBookmark(item.getBookmarkId());
    }

    @Override
    public BookmarkItem updateBookmark(String userId, int bookmarkId, Integer folderId, boolean setMemo, String memo) {
        BookmarkItem existing = requireOwnedBookmark(userId, bookmarkId);
        Integer nextFolder = null;
        if (folderId != null && !folderId.equals(existing.getFolderId())) {
            requireOwnedFolder(userId, folderId);
            nextFolder = folderId;
        }
        String cleanMemo = setMemo ? cleanMemo(memo) : null;
        if (nextFolder == null && !setMemo) {
            return existing;
        }
        try {
            mapper.updateBookmark(bookmarkId, nextFolder, setMemo, cleanMemo);
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("옮기려는 폴더에 이미 같은 장소가 있어요.");
        }
        return mapper.findBookmark(bookmarkId);
    }

    @Override
    public void removeBookmark(String userId, int bookmarkId) {
        requireOwnedBookmark(userId, bookmarkId);
        mapper.deleteBookmark(bookmarkId);
    }

    // ======================= 내부 =======================

    private BookmarkFolder ensureDefaultFolder(String userId) {
        BookmarkFolder existing = mapper.findDefaultFolder(userId);
        if (existing != null) {
            return existing;
        }
        BookmarkFolder folder = new BookmarkFolder();
        folder.setUserId(userId);
        folder.setName(DEFAULT_FOLDER_NAME);
        folder.setDefault(true);
        try {
            mapper.insertFolder(folder);
            BookmarkFolder saved = mapper.findFolder(folder.getFolderId());
            return saved != null ? saved : folder;
        } catch (DuplicateKeyException e) {
            BookmarkFolder again = mapper.findDefaultFolder(userId);
            if (again != null) {
                return again;
            }
            List<BookmarkFolder> all = mapper.listFolders(userId);
            if (!all.isEmpty()) {
                return all.get(0);
            }
            throw e;
        }
    }

    private BookmarkFolder requireOwnedFolder(String userId, int folderId) {
        BookmarkFolder folder = mapper.findFolder(folderId);
        if (folder == null || !userId.equals(folder.getUserId())) {
            throw ApiException.notFound("찜 폴더를 찾을 수 없어요.");
        }
        return folder;
    }

    private BookmarkItem requireOwnedBookmark(String userId, int bookmarkId) {
        BookmarkItem item = mapper.findBookmark(bookmarkId);
        if (item == null || !userId.equals(item.getUserId())) {
            throw ApiException.notFound("찜한 장소를 찾을 수 없어요.");
        }
        return item;
    }

    private String cleanFolderName(String name) {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty() || clean.length() > MAX_FOLDER_NAME) {
            throw ApiException.badRequest("폴더 이름은 1~40자로 써 주세요.");
        }
        return clean;
    }

    private String cleanMemo(String memo) {
        if (memo == null || memo.isBlank()) {
            return null;
        }
        String clean = memo.trim();
        if (clean.length() > MAX_MEMO) {
            throw ApiException.badRequest("메모는 100자까지 쓸 수 있어요.");
        }
        return clean;
    }

    private String normalizeTypeOrNull(String targetType) {
        if (targetType == null || targetType.isBlank()) {
            return null;
        }
        String up = targetType.trim().toUpperCase(Locale.ROOT);
        return TYPES.contains(up) ? up : null;
    }

    private String inferType(BookmarkRequest req) {
        if (req.targetType() != null && !req.targetType().isBlank()) {
            String up = req.targetType().trim().toUpperCase(Locale.ROOT);
            if (!TYPES.contains(up)) {
                throw ApiException.badRequest("찜할 장소 유형을 확인해 주세요.");
            }
            return up;
        }
        if (req.attractionNo() != null) return "ATTRACTION";
        if (req.hotplaceId() != null) return "HOTPLACE";
        if (req.kakaoPlaceId() != null && !req.kakaoPlaceId().isBlank()) return "KAKAO";
        throw ApiException.badRequest("찜할 장소를 골라 주세요.");
    }
}
