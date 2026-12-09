package com.ssafy.bu0305.friend;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** friendships : lo·hi 는 항상 FriendService.pair 로 정렬한 값 */
@Mapper
public interface FriendMapper {

    Friendship find(@Param("lo") String lo, @Param("hi") String hi);

    /** 같은 쌍을 동시에 다루지 않도록 행 잠금 (없으면 null — 동시 insert 는 PK 가 막는다) */
    Friendship findForUpdate(@Param("lo") String lo, @Param("hi") String hi);

    int insert(@Param("lo") String lo, @Param("hi") String hi, @Param("requesterId") String requesterId);

    int accept(@Param("lo") String lo, @Param("hi") String hi);

    int delete(@Param("lo") String lo, @Param("hi") String hi);

    /** 내가 들어간 모든 줄 (otherId·otherName 채움), 최근 순 */
    List<Friendship> listFor(@Param("userId") String userId);

    int countAccepted(@Param("userId") String userId);

    int countSentPending(@Param("userId") String userId);

    /** 같은 여행방 멤버 중 아직 친구도 요청도 아닌 사람 */
    List<FriendSuggestion> suggestions(@Param("userId") String userId, @Param("limit") int limit);

    /** 이름 또는 아이디로 회원 검색 (관리자·본인 제외, 현재 친구 관계 포함) */
    List<FriendSearchItem> searchMembers(@Param("userId") String userId, @Param("keyword") String keyword,
            @Param("rawKeyword") String rawKeyword, @Param("limit") int limit);
}
