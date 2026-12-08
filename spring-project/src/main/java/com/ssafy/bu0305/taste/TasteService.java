package com.ssafy.bu0305.taste;

import java.util.List;
import java.util.Map;

/** 밸런스 게임 : 질문 · 내 결과 저장·조회·지우기 */
public interface TasteService {
    TasteProfile preview(String answers);

    /** { set, axes:[{key,left,right}], questions:[{no,axis,emojiA,a,emojiB,b}] } */
    Map<String, Object> questions();

    /** 아직 안 했으면 null */
    TasteProfile mine(String userId);

    TasteProfile save(String userId, String answers);

    void reset(String userId);

    /** 이 사람들 중 취향을 저장한 사람의 결과 (답은 빼고) — 친구·여행방 합의용 */
    List<TasteProfile> profiles(List<String> userIds);
}
