package com.ssafy.bu0305.ai.itinerary;

import java.time.LocalDate;
import java.util.List;

public record NormalizedRequest(RegionScope region, LocalDate start, LocalDate end, int people, String companions,
        String style, List<String> assumptions, String baseDraftId, String refineNote) {
}
