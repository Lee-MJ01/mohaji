package com.ssafy.bu0305.taste;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.model.dto.Attraction;

/** 여러 사람 취향 합치기 · 관광지 특징 (DB 없이) */
class GroupTasteTest {

    private static Map<TasteAxis, Integer> person(int pace, int active, int nature, int food, int culture, int budget) {
        Map<TasteAxis, Integer> m = new EnumMap<>(TasteAxis.class);
        m.put(TasteAxis.PACE, pace);
        m.put(TasteAxis.ACTIVE, active);
        m.put(TasteAxis.NATURE, nature);
        m.put(TasteAxis.FOOD, food);
        m.put(TasteAxis.CULTURE, culture);
        m.put(TasteAxis.BUDGET, budget);
        return m;
    }

    private static GroupTaste.Axis axis(GroupTaste.Result r, String key) {
        return r.axes().stream().filter(a -> a.key().equals(key)).findFirst().orElseThrow();
    }

    @Test
    void 같은_편_갈림_반반() {
        GroupTaste.Result r = GroupTaste.of(List.of(
                person(-100, 100, 100, 0, 50, 0),
                person(-50, -100, 100, 0, -50, 0)));
        assertEquals("AGREE", axis(r, "pace").state());
        assertEquals("다 같이 여유", axis(r, "pace").text());
        assertEquals(-75, axis(r, "pace").mean());
        assertEquals("SPLIT", axis(r, "active").state()); // 100 vs -100
        assertEquals("힐링 vs 액티브", axis(r, "active").text()); // "갈려요" 는 화면이 앞에 붙인다
        assertEquals("MIXED", axis(r, "culture").state()); // 50 vs -50 : 폭 100 은 갈림 아님
        assertEquals(List.of(GroupTaste.TIPS.get(TasteAxis.ACTIVE)), r.tips());
        assertEquals("하루 3~4곳이면 충분해요.", r.perDay());
        assertEquals(2, r.count());
    }

    @Test
    void 모든_축이_정반대인_두_사람은_무엇이든_좋은_여행자가_아니다() {
        GroupTaste.Result r = GroupTaste.of(List.of(
                person(-100, -100, -100, -100, -100, -100),
                person(100, 100, 100, 100, 100, 100)));
        assertTrue(r.axes().stream().allMatch(a -> a.state().equals("SPLIT")));
        assertEquals("취향이 달라서 더 재밌는 팀", r.typeName());
    }

    @Test
    void 한_명이면_갈림이_없고_아무도_없으면_빈_결과() {
        GroupTaste.Result one = GroupTaste.of(List.of(person(100, -100, 0, 0, 0, 0)));
        assertTrue(one.axes().stream().noneMatch(a -> a.state().equals("SPLIT")));
        assertEquals("빡빡", axis(one, "pace").text());

        GroupTaste.Result none = GroupTaste.of(List.of());
        assertEquals(0, none.count());
        assertNull(none.typeName());
        assertTrue(none.tips().isEmpty());
    }

    private static Attraction place(String title, int type) {
        Attraction a = new Attraction();
        a.setTitle(title);
        a.setContentTypeId(type);
        return a;
    }

    @Test
    void 관광지_특징은_유형과_이름으로() {
        assertEquals(Map.of(TasteAxis.NATURE, 1), TasteFeatures.of(place("정방폭포", 12)));
        assertEquals(Map.of(TasteAxis.CULTURE, 1), TasteFeatures.of(place("경복궁", 12)));
        assertEquals(Map.of(TasteAxis.FOOD, 1), TasteFeatures.of(place("우도해녀식당", 39)));
        assertEquals(Map.of(TasteAxis.FOOD, 1), TasteFeatures.of(place("그리운바다성산포", 39)), "음식점 이름의 바다는 자연이 아님");
        assertEquals(Map.of(TasteAxis.ACTIVE, 1, TasteAxis.NATURE, 1), TasteFeatures.of(place("중문 서핑 해변", 28)));
        assertEquals(Map.of(TasteAxis.NATURE, -1, TasteAxis.CULTURE, -1), TasteFeatures.of(place("동대문 쇼핑몰", 38)));
        assertEquals(-1, TasteFeatures.of(place("산방산 탄산온천", 12)).get(TasteAxis.ACTIVE));
    }

    @Test
    void 취향에_맞는_곳이_점수가_높고_이유가_붙는다() {
        Map<TasteAxis, Integer> natureLover = person(0, 0, 100, -100, 0, 0);
        Map<TasteAxis, Integer> waterfall = TasteFeatures.of(place("정방폭포", 12));
        Map<TasteAxis, Integer> restaurant = TasteFeatures.of(place("우도해녀식당", 39));
        assertTrue(GroupTaste.match(natureLover, waterfall) > GroupTaste.match(natureLover, restaurant));
        assertEquals(List.of("#자연"), GroupTaste.reasons(natureLover, waterfall));
        assertEquals(List.of(), GroupTaste.reasons(natureLover, restaurant));
    }
}
