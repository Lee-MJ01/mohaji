package com.ssafy.bu0305.taste;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

/** 전국 추천 선택 규칙 (DB 없이) */
class RoomTasteSelectTest {

    private static RoomTasteService.Pick pick(int no, int sido, int type, double score) {
        return new RoomTasteService.Pick(no, "장소" + no, "주소", "img", type, 37.0, 127.0, score, List.of("#자연"),
                sido, "시도" + sido, null);
    }

    private static Map<TasteAxis, Integer> means() {
        Map<TasteAxis, Integer> m = new EnumMap<>(TasteAxis.class);
        for (TasteAxis a : TasteAxis.values()) {
            m.put(a, 0);
        }
        return m;
    }

    @Test
    void 전국은_시도당_최대_2곳으로_총_12곳() {
        List<RoomTasteService.Pick> all = new ArrayList<>();
        int no = 1;
        for (int sido = 1; sido <= 17; sido++) {
            for (int i = 0; i < 6; i++) {
                all.add(pick(no++, sido, new int[] { 12, 14, 28, 38 }[i % 4], 10 - i));
            }
        }
        List<RoomTasteService.Pick> out = RoomTasteService.select(all, means(), "r1", RoomTasteService.PER_SIDO);
        assertEquals(RoomTasteService.RECOMMEND, out.size());
        out.stream().collect(Collectors.groupingBy(RoomTasteService.Pick::sidoCode))
                .values().forEach(list -> assertTrue(list.size() <= 2));
    }

    @Test
    void 시도가_하나뿐이면_시도_제한_없이_유형_제한만() {
        List<RoomTasteService.Pick> all = new ArrayList<>();
        for (int i = 1; i <= 30; i++) {
            all.add(pick(i, 39, i % 3 == 0 ? 14 : i % 3 == 1 ? 12 : 28, 30 - i));
        }
        List<RoomTasteService.Pick> out = RoomTasteService.select(all, means(), "r1", Integer.MAX_VALUE);
        assertEquals(RoomTasteService.RECOMMEND, out.size());
        out.stream().collect(Collectors.groupingBy(RoomTasteService.Pick::contentTypeId))
                .values().forEach(list -> assertTrue(list.size() <= RoomTasteService.PER_TYPE));
    }

    @Test
    void 점수_높은_순() {
        List<RoomTasteService.Pick> out = RoomTasteService.select(
                List.of(pick(1, 1, 12, 1.0), pick(2, 2, 14, 5.0), pick(3, 3, 28, 3.0)), means(), "r1", 2);
        assertEquals(List.of(2, 3, 1), out.stream().map(RoomTasteService.Pick::no).toList());
    }
}
