package com.ssafy.bu0305.room;

import com.ssafy.bu0305.room.dto.MessagePage;
import com.ssafy.bu0305.room.dto.RoomMessage;

/** 방 대화: 불러오기·보내기와, 다른 서비스가 쓰는 시스템 메시지 헬퍼 */
public interface RoomChatService {

    /** 멤버만. before(메시지 id)보다 오래된 50개를 오래된 → 최신 순으로. before 가 null 이면 가장 최근 50개 */
    MessagePage list(String roomId, String userId, Long before);

    /** 멤버만. 앞뒤 공백을 지운 1~500자를 저장하고 CHAT 이벤트를 발행한다 */
    RoomMessage send(String roomId, String userId, String content);

    /** 시스템 메시지(입장·나가기 등)를 저장하고 CHAT 이벤트를 발행한다. 호출하는 쪽 트랜잭션 안에서 실행 */
    void system(String roomId, String text);
}
