package com.ssafy.bu0305.ai.itinerary;

public sealed interface NormalizeResult
        permits NormalizeResult.Ok, NormalizeResult.NeedDate, NormalizeResult.Rejected {

    record Ok(NormalizedRequest request) implements NormalizeResult {
    }

    /** 날짜가 없어 되물어야 한다 ("언제 가세요?") */
    record NeedDate() implements NormalizeResult {
    }

    record Rejected(String message) implements NormalizeResult {
    }
}
