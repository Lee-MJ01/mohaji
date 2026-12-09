package com.ssafy.bu0305.room;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.room.dto.RoomMember;
import com.ssafy.bu0305.room.dto.RoomTask;
import com.ssafy.bu0305.room.dto.RoomWish;
import com.ssafy.bu0305.room.dto.TaskBatchResult;
import com.ssafy.bu0305.room.dto.TaskRequest;
import com.ssafy.bu0305.room.dto.TripRoom;
import com.ssafy.bu0305.room.dto.WishRequest;
import com.ssafy.bu0305.room.event.RoomEvent.Actor;
import com.ssafy.bu0305.room.event.RoomEventPublisher;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class RoomBoardServiceImpl implements RoomBoardService {

    static final int MAX_WISHES = 100;
    static final int MAX_MEMO = 100;
    static final int MAX_TASKS = 100;
    static final int MAX_TASK_TITLE = 60;

    private final TripRoomMapper mapper;
    private final AttractionMapper attractionMapper;
    private final RoomAccess access;
    private final RoomEventPublisher publisher;
    /** 27_wishes_and_bookmarks.sql 적용 감지(적용된 뒤 true 로 캐시) */
    private volatile boolean customWishReady = false;

    // ======================= 찜 =======================

    @Override
    public RoomWish addWish(String roomId, String userId, Integer attractionNo, String memo) {
        return addWish(roomId, userId, new WishRequest(attractionNo, memo));
    }

    @Override
    public RoomWish addWish(String roomId, String userId, WishRequest request) {
        TripRoom room = access.requireMember(roomId, userId, true); // 방 행을 잠가 100개 제한을 정확히 센다
        access.requirePlanning(room);
        if (request == null) {
            throw ApiException.badRequest("찜할 장소를 골라 주세요.");
        }
        String cleanMemo = request.memo() == null || request.memo().isBlank() ? null : request.memo().trim();
        if (cleanMemo != null && cleanMemo.length() > MAX_MEMO) {
            throw ApiException.badRequest("메모는 100자까지 쓸 수 있어요.");
        }

        if (request.attractionNo() != null) {
            return insertAttractionWish(roomId, userId, request.attractionNo(), cleanMemo);
        }

        String kakaoId = request.kakaoPlaceId() == null ? "" : request.kakaoPlaceId().trim();
        if (kakaoId.isEmpty()) {
            throw ApiException.badRequest("찜할 장소를 골라 주세요.");
        }
        if (kakaoId.length() > 30) {
            throw ApiException.badRequest("장소 정보를 다시 확인해 주세요.");
        }
        String placeName = request.placeName() == null ? "" : request.placeName().trim();
        if (placeName.isEmpty() || placeName.length() > 100) {
            throw ApiException.badRequest("장소 이름은 1~100자로 입력해 주세요.");
        }
        String placeAddr = request.placeAddr() == null || request.placeAddr().isBlank()
                ? null : request.placeAddr().trim();
        if (placeAddr != null && placeAddr.length() > 200) {
            placeAddr = placeAddr.substring(0, 200);
        }
        String placeKind = "HOTEL".equalsIgnoreCase(request.placeKind()) ? "HOTEL" : "PLACE";
        if (mapper.countWishes(roomId) >= MAX_WISHES) {
            throw ApiException.conflict("찜은 방마다 100개까지 담을 수 있어요.");
        }
        if (!hasCustomWishSchema()) {
            throw ApiException.badRequest("카카오 장소 찜 기능을 쓰려면 최신 DB 업데이트(27번)가 필요해요.");
        }

        RoomWish wish = new RoomWish();
        wish.setRoomId(roomId);
        wish.setKakaoPlaceId(kakaoId);
        wish.setTitle(placeName);
        wish.setAddr1(placeAddr);
        wish.setLatitude(request.placeLat());
        wish.setLongitude(request.placeLng());
        wish.setPlaceSido(request.placeSido());
        wish.setPlaceGugun(request.placeGugun());
        wish.setPlaceKind(placeKind);
        wish.setAddedBy(userId);
        wish.setMemo(cleanMemo);
        try {
            mapper.insertCustomWish(wish);
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("이미 찜한 장소예요.");
        }
        mapper.touchActivity(roomId);
        RoomWish saved = findWishSmart(wish.getWishId(), userId);
        publisher.publish("WISH_ADDED", roomId, actor(roomId, userId), Map.of("wish", forEvent(saved)));
        return saved;
    }

    private RoomWish insertAttractionWish(String roomId, String userId, Integer attractionNo, String cleanMemo) {
        if (attractionMapper.selectByNo(attractionNo) == null) {
            throw ApiException.notFound("관광지를 찾을 수 없어요.");
        }
        if (mapper.countWishes(roomId) >= MAX_WISHES) {
            throw ApiException.conflict("찜은 방마다 100개까지 담을 수 있어요.");
        }
        RoomWish wish = new RoomWish();
        wish.setRoomId(roomId);
        wish.setAttractionNo(attractionNo);
        wish.setAddedBy(userId);
        wish.setMemo(cleanMemo);
        try {
            mapper.insertWish(wish);
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("이미 찜한 장소예요.");
        }
        mapper.touchActivity(roomId);
        RoomWish saved = findWishSmart(wish.getWishId(), userId);
        publisher.publish("WISH_ADDED", roomId, actor(roomId, userId), Map.of("wish", forEvent(saved)));
        return saved;
    }

    @Override
    public RoomWish updateWishMemo(String roomId, String userId, int wishId, String memo) {
        requirePlanningMember(roomId, userId);
        requireWishInRoom(roomId, wishId, userId);
        String cleanMemo = memo == null || memo.isBlank() ? null : memo.trim();
        if (cleanMemo != null && cleanMemo.length() > MAX_MEMO) {
            throw ApiException.badRequest("메모는 100자까지 쓸 수 있어요.");
        }
        mapper.updateWishMemo(wishId, cleanMemo);
        mapper.touchActivity(roomId);
        RoomWish saved = findWishSmart(wishId, userId);
        publisher.publish("WISH_UPDATED", roomId, actor(roomId, userId), Map.of("wish", forEvent(saved)));
        return saved;
    }

    @Override
    public void removeWish(String roomId, String userId, int wishId) {
        requirePlanningMember(roomId, userId);
        requireWishInRoom(roomId, wishId, userId);
        mapper.deleteWish(wishId);
        mapper.touchActivity(roomId);
        publisher.publish("WISH_REMOVED", roomId, actor(roomId, userId), Map.of("wishId", wishId));
    }

    @Override
    public RoomWish like(String roomId, String userId, int wishId, boolean liked) {
        requirePlanningMember(roomId, userId);
        requireWishInRoom(roomId, wishId, userId);
        int changed = liked ? mapper.insertLike(wishId, userId) : mapper.deleteLike(wishId, userId);
        RoomWish wish = findWishSmart(wishId, userId);
        if (changed > 0) { // 이미 그 상태면(멱등) 알릴 것이 없다
            mapper.touchActivity(roomId);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("wishId", wishId);
            payload.put("likeCount", wish.getLikeCount());
            payload.put("userId", userId);
            payload.put("liked", liked);
            publisher.publish("WISH_LIKED", roomId, actor(roomId, userId), payload);
        }
        return wish;
    }

    // ======================= 할 일 (확정된 뒤에도 가능) =======================

    @Override
    public RoomTask addTask(String roomId, String userId, String title, String assigneeId) {
        access.requireMember(roomId, userId, true);
        String clean = cleanTitle(title);
        if (assigneeId != null) {
            requireAssignee(roomId, assigneeId);
        }
        if (mapper.countTasks(roomId) >= MAX_TASKS) {
            throw ApiException.conflict("할 일은 방마다 100개까지 만들 수 있어요.");
        }
        RoomTask task = new RoomTask();
        task.setRoomId(roomId);
        task.setTitle(clean);
        task.setAssigneeId(assigneeId);
        task.setCreatedBy(userId);
        mapper.insertTask(task);
        mapper.touchActivity(roomId);
        RoomTask saved = mapper.findTask(task.getTaskId());
        publisher.publish("TASK_ADDED", roomId, actor(roomId, userId), Map.of("task", saved));
        return saved;
    }

    @Override
    public TaskBatchResult addTasksBatch(String roomId, String userId, List<String> titles) {
        access.requireMember(roomId, userId, true);
        if (titles == null || titles.isEmpty()) {
            throw ApiException.badRequest("추가할 할 일을 골라 주세요.");
        }
        List<RoomTask> existing = mapper.listTasks(roomId);
        Set<String> seen = new HashSet<>();
        for (RoomTask t : existing) {
            if (t.getTitle() != null) {
                seen.add(t.getTitle().trim().toLowerCase(Locale.ROOT));
            }
        }
        List<String> toInsert = new ArrayList<>();
        int skipped = 0;
        for (String raw : titles) {
            if (raw == null || raw.isBlank()) {
                skipped++;
                continue;
            }
            String clean = cleanTitle(raw);
            if (!seen.add(clean.toLowerCase(Locale.ROOT))) {
                skipped++;
                continue;
            }
            toInsert.add(clean);
        }
        if (existing.size() + toInsert.size() > MAX_TASKS) {
            throw ApiException.conflict("할 일은 방마다 100개까지 만들 수 있어요.");
        }
        List<RoomTask> added = new ArrayList<>();
        Actor actor = actor(roomId, userId);
        for (String clean : toInsert) {
            RoomTask task = new RoomTask();
            task.setRoomId(roomId);
            task.setTitle(clean);
            task.setCreatedBy(userId);
            mapper.insertTask(task);
            RoomTask saved = mapper.findTask(task.getTaskId());
            added.add(saved);
            publisher.publish("TASK_ADDED", roomId, actor, Map.of("task", saved));
        }
        if (!added.isEmpty()) {
            mapper.touchActivity(roomId);
        }
        return new TaskBatchResult(added, skipped);
    }

    @Override
    public RoomTask updateTask(String roomId, String userId, int taskId, TaskRequest patch) {
        access.requireMember(roomId, userId);
        requireTaskInRoom(roomId, taskId);
        String title = patch.title() == null ? null : cleanTitle(patch.title());
        boolean clear = Boolean.TRUE.equals(patch.clearAssignee());
        boolean setAssignee = clear || patch.assigneeId() != null;
        if (!clear && patch.assigneeId() != null) {
            requireAssignee(roomId, patch.assigneeId());
        }
        mapper.updateTask(taskId, title, setAssignee, clear ? null : patch.assigneeId(), patch.done());
        mapper.touchActivity(roomId);
        RoomTask saved = mapper.findTask(taskId);
        publisher.publish("TASK_UPDATED", roomId, actor(roomId, userId), Map.of("task", saved));
        return saved;
    }

    @Override
    public void removeTask(String roomId, String userId, int taskId) {
        access.requireMember(roomId, userId);
        requireTaskInRoom(roomId, taskId);
        mapper.deleteTask(taskId);
        mapper.touchActivity(roomId);
        publisher.publish("TASK_REMOVED", roomId, actor(roomId, userId), Map.of("taskId", taskId));
    }

    // ======================= 내부 =======================

    private void requirePlanningMember(String roomId, String userId) {
        access.requirePlanning(access.requireMember(roomId, userId));
    }

    /** 다른 방의 찜이거나 없으면 방 접근 거절과 같은 403 (존재를 드러내지 않는다) */
    private RoomWish requireWishInRoom(String roomId, int wishId, String userId) {
        RoomWish wish = findWishSmart(wishId, userId);
        if (wish == null || !roomId.equals(wish.getRoomId())) {
            throw ApiException.forbidden(RoomAccess.NOT_ALLOWED);
        }
        return wish;
    }

    private boolean hasCustomWishSchema() {
        if (customWishReady) {
            return true;
        }
        if (mapper.countCustomWishColumn() > 0) {
            customWishReady = true;
            return true;
        }
        return false;
    }

    private RoomWish findWishSmart(int wishId, String userId) {
        return hasCustomWishSchema() ? mapper.findWishExtended(wishId, userId) : mapper.findWish(wishId, userId);
    }

    private RoomTask requireTaskInRoom(String roomId, int taskId) {
        RoomTask task = mapper.findTask(taskId);
        if (task == null || !roomId.equals(task.getRoomId())) {
            throw ApiException.forbidden(RoomAccess.NOT_ALLOWED);
        }
        return task;
    }

    private void requireAssignee(String roomId, String assigneeId) {
        if (mapper.findMember(roomId, assigneeId) == null) {
            throw ApiException.badRequest("방 멤버만 담당자가 될 수 있어요.");
        }
    }

    private String cleanTitle(String title) {
        String clean = title == null ? "" : title.trim();
        if (clean.isEmpty() || clean.length() > MAX_TASK_TITLE) {
            throw ApiException.badRequest("할 일은 1~60자로 써 주세요.");
        }
        return clean;
    }

    /** 이벤트로 나가는 찜은 요청자 정보를 빼고(likedByMe=false) 보낸다. 받는 쪽이 자기 상태로 보정한다 */
    private RoomWish forEvent(RoomWish wish) {
        RoomWish copy = new RoomWish();
        copy.setWishId(wish.getWishId());
        copy.setRoomId(wish.getRoomId());
        copy.setAttractionNo(wish.getAttractionNo());
        copy.setKakaoPlaceId(wish.getKakaoPlaceId());
        copy.setTitle(wish.getTitle());
        copy.setAddr1(wish.getAddr1());
        copy.setFirstImage1(wish.getFirstImage1());
        copy.setLatitude(wish.getLatitude());
        copy.setLongitude(wish.getLongitude());
        copy.setPlaceSido(wish.getPlaceSido());
        copy.setPlaceGugun(wish.getPlaceGugun());
        copy.setPlaceKind(wish.getPlaceKind());
        copy.setAddedBy(wish.getAddedBy());
        copy.setAddedByName(wish.getAddedByName());
        copy.setMemo(wish.getMemo());
        copy.setLikeCount(wish.getLikeCount());
        copy.setLikedByMe(false);
        copy.setCreatedAt(wish.getCreatedAt());
        return copy;
    }

    private Actor actor(String roomId, String userId) {
        RoomMember m = mapper.findMember(roomId, userId);
        return new Actor(m.getUserId(), m.getUserName());
    }
}
