package com.ssafy.bu0305.room;

import java.util.List;

import com.ssafy.bu0305.room.dto.RoomTask;
import com.ssafy.bu0305.room.dto.RoomWish;
import com.ssafy.bu0305.room.dto.TaskBatchResult;
import com.ssafy.bu0305.room.dto.TaskRequest;
import com.ssafy.bu0305.room.dto.WishRequest;

/** 찜(👍)과 할 일 체크리스트. 반환되는 찜·할 일은 요청자 기준(likedByMe) */
public interface RoomBoardService {

    RoomWish addWish(String roomId, String userId, Integer attractionNo, String memo);

    /** D8: 관광지 또는 카카오 장소 찜 추가 */
    RoomWish addWish(String roomId, String userId, WishRequest request);

    RoomWish updateWishMemo(String roomId, String userId, int wishId, String memo);

    void removeWish(String roomId, String userId, int wishId);

    /** 멱등. liked=true 면 👍을 누르고 false 면 거둔다 */
    RoomWish like(String roomId, String userId, int wishId, boolean liked);

    RoomTask addTask(String roomId, String userId, String title, String assigneeId);

    TaskBatchResult addTasksBatch(String roomId, String userId, List<String> titles);

    RoomTask updateTask(String roomId, String userId, int taskId, TaskRequest patch);

    void removeTask(String roomId, String userId, int taskId);
}
