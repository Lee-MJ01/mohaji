package com.ssafy.bu0305.ai.agent;

import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;

/** SSE 이벤트. 이름은 conversation|step|draft|answer|done|error, data 는 JSON */
public sealed interface ChatEvent {

    String name();

    /** data 로 보낼 객체 (Draft 는 초안 자체) */
    Object payload();

    record Conversation(String id, String title) implements ChatEvent {
        public String name() {
            return "conversation";
        }

        public Object payload() {
            return this;
        }
    }

    record Step(String text) implements ChatEvent {
        public String name() {
            return "step";
        }

        public Object payload() {
            return this;
        }
    }

    record Draft(ItineraryDraft draft) implements ChatEvent {
        public String name() {
            return "draft";
        }

        public Object payload() {
            return draft;
        }
    }

    /** offTopic 이면 여행과 무관한 질문이라 안내만 했다는 뜻 (화면이 예시 질문을 함께 보여 준다) */
    record Answer(String text, boolean offTopic) implements ChatEvent {
        public String name() {
            return "answer";
        }

        public Object payload() {
            return this;
        }
    }

    record Done() implements ChatEvent {
        public String name() {
            return "done";
        }

        public Object payload() {
            return this;
        }
    }

    record Error(String message) implements ChatEvent {
        public String name() {
            return "error";
        }

        public Object payload() {
            return this;
        }
    }
}
