package com.ssafy.bu0305.friend;

import java.util.List;

/** 가벼운 친구 기능 : 요청·수락·거절(취소)·끊기·목록·추천. userId 는 모두 로그인한 사람 */
public interface FriendService {

    FriendList list(String userId);

    /** 같은 여행방에 있는 사람 중 아직 친구가 아닌 사람 (최대 10명) */
    List<FriendSuggestion> suggestions(String userId);

    /** 이름 또는 아이디로 친구 후보 검색 (최대 10명) */
    List<FriendSearchItem> search(String userId, String query);

    /**
     * 친구 요청. 상대가 이미 나에게 요청해 두었으면 바로 친구가 된다.
     * @return "PENDING"(요청 보냄) 또는 "ACCEPTED"(친구가 됨)
     */
    String request(String userId, String targetId);

    /** 받은 요청 수락 */
    void accept(String userId, String requesterId);

    /** 대기 중인 요청을 지운다 : 받은 요청이면 거절, 보낸 요청이면 취소 */
    void dismiss(String userId, String otherId);

    /** 친구 끊기 */
    void unfriend(String userId, String friendId);

    boolean areFriends(String a, String b);
}
