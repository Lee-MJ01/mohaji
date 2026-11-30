package com.ssafy.bu0305.ai.itinerary;

/** contentTypeId → 화면용 한글 유형 이름 */
final class ContentTypeLabel {

    private ContentTypeLabel() {
    }

    static String of(int contentTypeId) {
        return switch (contentTypeId) {
            case 12 -> "관광지";
            case 14 -> "문화시설";
            case 39 -> "음식점";
            case 32 -> "숙박";
            default -> "기타";
        };
    }
}
