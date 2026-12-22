package com.ssafy.bu0305.ai.chat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.ai.dto.DraftAlternative;
import com.ssafy.bu0305.ai.itinerary.DraftPlanConverter;
import com.ssafy.bu0305.ai.itinerary.DraftSwapService;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.service.PlanService;

import jakarta.servlet.http.HttpSession;

@Service
public class ConversationServiceImpl implements ConversationService {

    static final int TITLE_MAX = 30;
    private static final String FORBIDDEN = "볼 수 없는 대화예요.";

    private final AiChatMapper mapper;
    private final DbDraftStore dbDrafts;
    private final SessionChatStore sessionChat;
    private final PlanService planService;
    private final DraftSwapService draftSwapService;

    @Autowired
    public ConversationServiceImpl(AiChatMapper mapper, DbDraftStore dbDrafts, SessionChatStore sessionChat,
            PlanService planService, DraftSwapService draftSwapService) {
        this.mapper = mapper;
        this.dbDrafts = dbDrafts;
        this.sessionChat = sessionChat;
        this.planService = planService;
        this.draftSwapService = draftSwapService;
    }

    /** 단위 테스트 호환용 생성자 */
    ConversationServiceImpl(AiChatMapper mapper, DbDraftStore dbDrafts, SessionChatStore sessionChat,
            PlanService planService) {
        this(mapper, dbDrafts, sessionChat, planService, null);
    }

    private static String title(String firstMessage) {
        if (firstMessage == null || firstMessage.isBlank()) {
            return "새 대화";
        }
        String t = firstMessage.strip();
        return t.codePointCount(0, t.length()) <= TITLE_MAX ? t : t.substring(0, t.offsetByCodePoints(0, TITLE_MAX));
    }

    /** 본인 대화만 돌려준다. 남의 것·없는 것은 같은 403 */
    private AiConversation owned(String userId, String conversationId) {
        AiConversation c = conversationId == null ? null : mapper.findConversation(conversationId);
        if (c == null || userId == null || !userId.equals(c.userId())) {
            throw ApiException.forbidden(FORBIDDEN);
        }
        return c;
    }

    @Override
    @Transactional
    public AiConversation startOrGet(Member login, HttpSession session, String conversationId, String firstMessage) {
        if (login == null) {
            return new AiConversation(sessionChat.conversationId(session), null, title(firstMessage), null, null);
        }
        if (conversationId != null && !conversationId.isBlank()) {
            return owned(login.getUserId(), conversationId);
        }
        return createConversation(login, null, firstMessage);
    }

    @Override
    @Transactional
    public AiConversation startRoom(Member login, String roomId, String firstMessage) {
        return createConversation(login, roomId, firstMessage);
    }

    private AiConversation createConversation(Member login, String roomId, String firstMessage) {
        AiConversation created = new AiConversation(UUID.randomUUID().toString(), login.getUserId(),
                title(firstMessage), null, null, roomId);
        mapper.insertConversation(created);
        return mapper.findConversation(created.conversationId());
    }

    @Override
    public List<AiConversation> list(String userId) {
        return mapper.listConversations(userId);
    }

    @Override
    public ConversationDetail get(String userId, String conversationId) {
        AiConversation c = owned(userId, conversationId);
        List<ItineraryDraft> drafts = new ArrayList<>();
        for (String draftId : mapper.listDraftIds(conversationId)) {
            dbDrafts.find(draftId).map(this::withCoords).ifPresent(drafts::add);
        }
        return new ConversationDetail(c, mapper.allMessages(conversationId), drafts);
    }

    @Override
    @Transactional
    public void delete(String userId, String conversationId) {
        owned(userId, conversationId);
        mapper.deleteMessages(conversationId);
        mapper.deleteConversation(conversationId); // 초안은 FK ON DELETE CASCADE
    }

    @Override
    @Transactional
    public void migrateGuest(HttpSession session, String userId) {
        SessionChatStore.Snapshot guest = sessionChat.peek(session).orElse(null);
        if (guest == null) {
            return;
        }
        Map<String, ItineraryDraft> drafts = guestDrafts(session);
        boolean hasContent = !guest.messages().isEmpty() || !drafts.isEmpty();
        if (hasContent && mapper.findConversation(guest.conversationId()) == null) {
            String first = guest.messages().stream().filter(m -> "USER".equals(m[0])).map(m -> m[1]).findFirst()
                    .orElse(null);
            mapper.insertConversation(new AiConversation(guest.conversationId(), userId, title(first), null, null));
            for (String[] m : guest.messages()) {
                String linked = "ASSISTANT".equals(m[0]) ? draftIdIn(m[1], drafts) : null;
                mapper.insertMessage(new AiMessage(null, guest.conversationId(), m[0], m[1], linked, null));
            }
            drafts.values().forEach(dbDrafts::save);
        }
        sessionChat.remove(session);
        session.removeAttribute(SessionDraftStore.ATTR);
    }

    private static final java.util.regex.Pattern DRAFT_TAG = java.util.regex.Pattern.compile("\\[초안 ([0-9a-fA-F-]{36})\\]");

    /** 도우미 메시지 끝의 "[초안 id]" 가 이전할 초안 중 하나면 그 id, 아니면 null */
    private static String draftIdIn(String text, Map<String, ItineraryDraft> drafts) {
        if (text == null) {
            return null;
        }
        java.util.regex.Matcher m = DRAFT_TAG.matcher(text);
        while (m.find()) {
            String id = m.group(1);
            if (drafts.values().stream().anyMatch(d -> id.equals(d.draftId()))) {
                return id;
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, ItineraryDraft> guestDrafts(HttpSession session) {
        synchronized (session) {
            if (session.getAttribute(SessionDraftStore.ATTR) instanceof LinkedHashMap<?, ?> m) {
                return new LinkedHashMap<>((Map<String, ItineraryDraft>) m);
            }
            return new LinkedHashMap<>();
        }
    }

    @Override
    @Transactional
    public void recordUser(String conversationId, String text) {
        if (mapper.findConversation(conversationId) == null) {
            return;
        }
        mapper.insertMessage(new AiMessage(null, conversationId, "USER", text, null, null));
        mapper.touchConversation(conversationId);
    }

    @Override
    @Transactional
    public void recordAssistant(String conversationId, String text, String draftId) {
        if (mapper.findConversation(conversationId) == null) {
            return;
        }
        mapper.insertMessage(new AiMessage(null, conversationId, "ASSISTANT", text, draftId, null));
        mapper.touchConversation(conversationId);
    }

    @Override
    public ItineraryDraft getDraft(Member login, HttpSession session, String draftId) {
        if (login == null) {
            return new SessionDraftStore(session).find(draftId)
                    .map(this::withCoords)
                    .orElseThrow(() -> ApiException.forbidden(FORBIDDEN));
        }
        Map<String, Object> row = mapper.findDraft(draftId);
        if (row == null) {
            throw ApiException.forbidden(FORBIDDEN);
        }
        owned(login.getUserId(), (String) row.get("conversationId"));
        return dbDrafts.find(draftId)
                .map(this::withCoords)
                .orElseThrow(() -> ApiException.forbidden(FORBIDDEN));
    }

    @Override
    public int saveDraftAsPlan(Member login, HttpSession session, String draftId, LocalDate startDate, String planTitle) {
        ItineraryDraft draft = getDraft(login, session, draftId);
        return planService.create(login, DraftPlanConverter.toRequest(draft, startDate, planTitle));
    }

    @Override
    public List<DraftAlternative> getDraftAlternatives(Member login, HttpSession session, String draftId,
            int dayNo, int seq) {
        if (draftSwapService == null) {
            return List.of();
        }
        ItineraryDraft draft = getDraft(login, session, draftId);
        return draftSwapService.alternatives(draft, dayNo, seq);
    }

    @Override
    @Transactional
    public ItineraryDraft swapDraftItem(Member login, HttpSession session, String draftId, int dayNo, int seq,
            int attractionNo) {
        if (draftSwapService == null) {
            throw ApiException.badRequest("장소 교체 기능을 사용할 수 없어요.");
        }
        ItineraryDraft draft = getDraft(login, session, draftId);
        ItineraryDraft updated = draftSwapService.swap(draft, dayNo, seq, attractionNo);
        if (login == null) {
            new SessionDraftStore(session).update(updated);
        } else {
            dbDrafts.update(updated);
            mapper.touchConversation(updated.conversationId());
        }
        return updated;
    }

    private ItineraryDraft withCoords(ItineraryDraft draft) {
        return draftSwapService == null ? draft : draftSwapService.enrichCoordinates(draft);
    }
}
