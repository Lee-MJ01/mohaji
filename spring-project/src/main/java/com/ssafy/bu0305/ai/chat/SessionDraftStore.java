package com.ssafy.bu0305.ai.chat;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.function.BooleanSupplier;

import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;

import jakarta.servlet.http.HttpSession;

/** 비로그인 방문자의 일정 초안을 세션에 보관한다 (최근 5개, 넘치면 오래된 것부터 지운다) */
public class SessionDraftStore implements DraftStore {

    public static final String ATTR = "AI_GUEST_DRAFTS";
    static final int MAX = 5;

    private final HttpSession session;
    private final BooleanSupplier current;

    public SessionDraftStore(HttpSession session) {
        this(session, () -> true);
    }

    public SessionDraftStore(HttpSession session, BooleanSupplier current) {
        this.session = session;
        this.current = current;
    }

    @SuppressWarnings("unchecked")
    private LinkedHashMap<String, ItineraryDraft> drafts() {
        Object drafts = session.getAttribute(ATTR);
        if (drafts instanceof LinkedHashMap<?, ?>) {
            return (LinkedHashMap<String, ItineraryDraft>) drafts;
        }
        LinkedHashMap<String, ItineraryDraft> created = new LinkedHashMap<>();
        session.setAttribute(ATTR, created);
        return created;
    }

    @Override
    public void save(ItineraryDraft draft) {
        synchronized (session) {
            if (!current.getAsBoolean()) {
                return;
            }
            LinkedHashMap<String, ItineraryDraft> drafts = drafts();
            drafts.put(draft.draftId(), draft);
            Iterator<String> oldest = drafts.keySet().iterator();
            while (drafts.size() > MAX) {
                oldest.next();
                oldest.remove();
            }
        }
    }

    @Override
    public Optional<ItineraryDraft> find(String draftId) {
        synchronized (session) {
            return current.getAsBoolean() ? Optional.ofNullable(drafts().get(draftId)) : Optional.empty();
        }
    }

    @Override
    public Optional<ItineraryDraft> latest(String conversationId) {
        synchronized (session) {
            // 넣은 순서를 지키는 맵이라 맨 뒤가 가장 최근이다
            return !current.getAsBoolean() ? Optional.empty()
                    : drafts().values().stream().filter(d -> conversationId.equals(d.conversationId()))
                            .reduce((older, newer) -> newer);
        }
    }
}
