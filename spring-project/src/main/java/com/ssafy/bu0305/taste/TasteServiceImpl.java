package com.ssafy.bu0305.taste;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class TasteServiceImpl implements TasteService {

    private final TasteMapper mapper;

    @Override
    public Map<String, Object> questions() {
        List<Map<String, String>> axes = new ArrayList<>();
        for (TasteAxis a : TasteAxis.values()) {
            axes.add(Map.of("key", a.key(), "left", a.left(), "right", a.right()));
        }
        // aRight(어느 쪽이 +인지)는 화면에 필요 없어 내보내지 않는다
        List<Map<String, Object>> qs = TasteQuestions.ALL.stream().map(q -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("no", q.no());
            m.put("axis", q.axis().key());
            m.put("emojiA", q.emojiA());
            m.put("a", q.a());
            m.put("emojiB", q.emojiB());
            m.put("b", q.b());
            return m;
        }).toList();
        return Map.of("set", TasteQuestions.SET, "minPicked", TasteScorer.MIN_PICKED, "axes", axes, "questions", qs);
    }

    @Override
    public TasteProfile mine(String userId) {
        TasteRow row = mapper.find(userId);
        // 질문 목록이 바뀐 뒤의 예전 결과는 없는 것으로 본다 (다시 하기)
        return row == null || row.getQuestionSet() != TasteQuestions.SET ? null : TasteProfile.of(row, true);
    }

    @Override
    @Transactional
    public TasteProfile save(String userId, String answers) {
        mapper.upsert(score(userId, answers));
        return TasteProfile.of(mapper.find(userId), true);
    }

    @Override
    public TasteProfile preview(String answers) {
        return TasteProfile.of(score(null, answers), true);
    }

    private static TasteRow score(String userId, String answers) {
        String clean = TasteScorer.clean(answers);
        TasteRow row = new TasteRow();
        row.setUserId(userId);
        row.setQuestionSet(TasteQuestions.SET);
        row.setAnswers(clean);
        row.setScores(TasteScorer.score(clean));
        return row;
    }

    @Override
    @Transactional
    public void reset(String userId) {
        mapper.delete(userId);
    }

    @Override
    public List<TasteProfile> profiles(List<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        return mapper.findAll(userIds).stream()
                .filter(r -> r.getQuestionSet() == TasteQuestions.SET)
                .map(r -> TasteProfile.of(r, false))
                .toList();
    }
}
