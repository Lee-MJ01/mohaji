package com.ssafy.bu0305.room;

import java.util.regex.Pattern;

/** 신규 영수증과 기존 연·월 폴더 경로를 구분한다. */
public final class ReceiptPaths {

    public static final String PREFIX = "/uploads/receipts/";
    private static final String SEGMENT = "[A-Za-z0-9_-]+";
    private static final String IMAGE = SEGMENT + "\\.(?i:jpg|jpeg|png|webp|gif)";
    private static final Pattern ROOM = Pattern.compile(SEGMENT);
    private static final Pattern SCOPED = Pattern.compile(SEGMENT + "/" + IMAGE);
    private static final Pattern LEGACY = Pattern.compile("[0-9]{4}/[0-9]{2}/" + IMAGE);

    private ReceiptPaths() {
    }

    public static boolean validRoomId(String roomId) {
        return roomId != null && roomId.length() <= 64 && ROOM.matcher(roomId).matches();
    }

    public static boolean inRoom(String path, String roomId) {
        return validRoomId(roomId) && matches(path, SCOPED) && path.startsWith(PREFIX + roomId + "/");
    }

    public static boolean legacy(String path) {
        return matches(path, LEGACY);
    }

    public static boolean valid(String path) {
        return matches(path, SCOPED) || legacy(path);
    }

    private static boolean matches(String path, Pattern pattern) {
        return path != null && path.length() <= 255 && path.startsWith(PREFIX)
                && pattern.matcher(path.substring(PREFIX.length())).matches();
    }
}
