package com.ssafy.bu0305.ai.chat;

import java.util.List;
import java.util.Map;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface AiChatMapper {

    int insertConversation(AiConversation conversation);

    AiConversation findConversation(@Param("id") String id);

    /** 최근 갱신순 */
    List<AiConversation> listConversations(@Param("userId") String userId);

    int touchConversation(@Param("id") String id);

    int deleteConversation(@Param("id") String id);

    int insertMessage(AiMessage message);

    /** 최근 limit 개를 오래된 -> 최신 순으로 */
    List<AiMessage> recentMessages(@Param("conversationId") String conversationId, @Param("limit") int limit);

    List<AiMessage> allMessages(@Param("conversationId") String conversationId);

    int deleteMessages(@Param("conversationId") String conversationId);

    int insertDraft(@Param("draftId") String draftId, @Param("conversationId") String conversationId,
            @Param("bodyJson") String bodyJson);

    int updateDraft(@Param("draftId") String draftId, @Param("bodyJson") String bodyJson);

    /** conversationId, body 키를 가진 Map (없으면 null) */
    Map<String, Object> findDraft(@Param("draftId") String draftId);

    List<String> listDraftIds(@Param("conversationId") String conversationId);
}
