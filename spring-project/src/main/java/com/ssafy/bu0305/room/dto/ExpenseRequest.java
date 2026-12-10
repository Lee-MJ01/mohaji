package com.ssafy.bu0305.room.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.deser.jdk.NumberDeserializers.IntegerDeserializer;

/** 여행방 지출 등록·수정 요청 (shares 가 있으면 직접 분배, 없으면 participantIds 로 N분의 1) */
public record ExpenseRequest(
        String payerId,
        String title,
        String category,
        @JsonDeserialize(using = WholeWon.class) Integer amount,
        LocalDate spentDate,
        String memo,
        List<String> participantIds,
        @JsonDeserialize(contentUsing = WholeWon.class) Map<String, Integer> shares,
        String receiptPath) {

    static final class WholeWon extends ValueDeserializer<Integer> {
        private final IntegerDeserializer integers = new IntegerDeserializer(Integer.class, null);

        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) {
            if (parser.hasToken(JsonToken.VALUE_NUMBER_FLOAT)) {
                return context.reportInputMismatch(Integer.class, "Expense amounts must be whole won");
            }
            return integers.deserialize(parser, context);
        }
    }
}
