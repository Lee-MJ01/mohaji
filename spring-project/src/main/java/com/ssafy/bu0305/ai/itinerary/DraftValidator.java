package com.ssafy.bu0305.ai.itinerary;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;
import com.ssafy.bu0305.ai.itinerary.IssueJudge.JudgedIssue;
import com.ssafy.bu0305.model.dto.News;
import com.ssafy.bu0305.util.GeoUtil;

/** ⑤ 검증: 후보 밖·중복 장소 제거, 근거 없는 이슈 제거, 하루 이동 한도 확인 */
@Component
public class DraftValidator {

    /** overLimitDay 가 null 이면 통과 */
    public record Validation(List<ItineraryDraft.Day> days, List<ItineraryDraft.Issue> issues,
            List<String> warnings, Integer overLimitDay) {
    }

    public Validation validate(List<ItineraryDraft.Day> days, List<JudgedIssue> judged, CandidatePool pool,
            RegionScope scope) {
        Map<Integer, Candidate> byNo = new HashMap<>();
        for (Candidate c : pool.attractions()) {
            byNo.put(c.attractionNo(), c);
        }
        Set<Integer> seen = new HashSet<>();
        List<ItineraryDraft.Day> cleaned = new ArrayList<>();
        Integer over = null;
        for (ItineraryDraft.Day d : days) {
            List<ItineraryDraft.Item> items = new ArrayList<>();
            Candidate prev = null;
            double km = 0;
            for (ItineraryDraft.Item it : d.items()) {
                Candidate c = byNo.get(it.attractionNo());
                boolean blank = it.name() == null || it.name().isBlank();
                if (c == null || blank || !seen.add(it.attractionNo())) {
                    continue;
                }
                if (prev != null) {
                    km += GeoUtil.km(prev.lat(), prev.lng(), c.lat(), c.lng());
                }
                prev = c;
                items.add(new ItineraryDraft.Item(items.size() + 1, it.attractionNo(), it.name(), it.contentType(),
                        it.time(), it.stayMin(), it.reason(), validAlt(it, byNo)));
            }
            if (over == null && km > scope.dailyLimitKm()) {
                over = d.dayNo();
            }
            cleaned.add(new ItineraryDraft.Day(d.dayNo(), d.date(), d.weather(), items));
        }
        return new Validation(cleaned, issues(judged, pool), new ArrayList<>(), over);
    }

    /** 비 오면 대안이 자기 자신이거나 후보 밖이면 지운다 */
    private static ItineraryDraft.Alt validAlt(ItineraryDraft.Item it, Map<Integer, Candidate> byNo) {
        ItineraryDraft.Alt alt = it.indoorAlt();
        if (alt == null || alt.attractionNo() == it.attractionNo() || !byNo.containsKey(alt.attractionNo())) {
            return null;
        }
        return alt;
    }

    /** 일차별 직선거리 합(km) */
    public double dayKm(ItineraryDraft.Day day, CandidatePool pool) {
        Map<Integer, Candidate> byNo = new HashMap<>();
        for (Candidate c : pool.attractions()) {
            byNo.put(c.attractionNo(), c);
        }
        double km = 0;
        Candidate prev = null;
        for (ItineraryDraft.Item it : day.items()) {
            Candidate c = byNo.get(it.attractionNo());
            if (c == null) {
                continue;
            }
            if (prev != null) {
                km += GeoUtil.km(prev.lat(), prev.lng(), c.lat(), c.lng());
            }
            prev = c;
        }
        return km;
    }

    private static List<ItineraryDraft.Issue> issues(List<JudgedIssue> judged, CandidatePool pool) {
        List<ItineraryDraft.Issue> out = new ArrayList<>();
        if (judged == null) {
            return out;
        }
        Map<Integer, News> news = new HashMap<>();
        if (pool.news() != null) {
            for (News n : pool.news()) {
                if (n.getNewsId() != null) {
                    news.put(n.getNewsId(), n);
                }
            }
        }
        boolean hasWeather = pool.weather() != null && !pool.weather().isEmpty();
        for (JudgedIssue j : judged) {
            if (j == null || j.kind() == null || j.sourceType() == null) {
                continue;
            }
            String kind = j.kind().trim().toUpperCase(Locale.ROOT);
            String type = j.sourceType().trim().toUpperCase(Locale.ROOT);
            if (!kind.equals("AVOID") && !kind.equals("RECOMMEND")) {
                continue;
            }
            if (type.equals("NEWS")) {
                News n = j.newsId() == null ? null : news.get(j.newsId());
                if (n == null) {
                    continue;
                }
                out.add(new ItineraryDraft.Issue(kind, j.target(), j.reason(),
                        new ItineraryDraft.Source("NEWS", n.getNewsId(), n.getLink(), NewsTitleCleaner.clean(n.getTitle()))));
            } else if (type.equals("WEATHER") && hasWeather) {
                out.add(new ItineraryDraft.Issue(kind, j.target(), j.reason(),
                        new ItineraryDraft.Source("WEATHER", null, null, null)));
            }
        }
        return out;
    }
}
