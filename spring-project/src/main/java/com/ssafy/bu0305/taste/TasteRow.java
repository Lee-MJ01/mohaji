package com.ssafy.bu0305.taste;

import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.Map;

import lombok.Data;

/** user_tastes 한 줄 */
@Data
public class TasteRow {
    private String userId;
    private int questionSet;
    private String answers;
    private int pace;
    private int active;
    private int nature;
    private int food;
    private int culture;
    private int budget;
    private LocalDateTime updatedAt;

    public Map<TasteAxis, Integer> scores() {
        Map<TasteAxis, Integer> m = new EnumMap<>(TasteAxis.class);
        m.put(TasteAxis.PACE, pace);
        m.put(TasteAxis.ACTIVE, active);
        m.put(TasteAxis.NATURE, nature);
        m.put(TasteAxis.FOOD, food);
        m.put(TasteAxis.CULTURE, culture);
        m.put(TasteAxis.BUDGET, budget);
        return m;
    }

    public void setScores(Map<TasteAxis, Integer> s) {
        pace = s.get(TasteAxis.PACE);
        active = s.get(TasteAxis.ACTIVE);
        nature = s.get(TasteAxis.NATURE);
        food = s.get(TasteAxis.FOOD);
        culture = s.get(TasteAxis.CULTURE);
        budget = s.get(TasteAxis.BUDGET);
    }
}
