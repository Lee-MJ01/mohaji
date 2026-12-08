package com.ssafy.bu0305.ai.itinerary;

public sealed interface NormalizeResult
        permits NormalizeResult.Ok, NormalizeResult.Rejected {

    record Ok(NormalizedRequest request) implements NormalizeResult {
    }

    record Rejected(String message) implements NormalizeResult {
    }
}
