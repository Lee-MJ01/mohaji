package com.ssafy.bu0305.ai.itinerary;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 고칠 기준 초안과 이번 요청을 합친다. 이번에 새로 말한 값만 바꾸고 지역·날짜·기간·인원·동행·스타일·이동수단·가정은 이어받는다.
 */
final class BaseDraft {

    enum Region { SAME, EXPANDED, CHANGED }

    /** 합친 요청. region 이 CHANGED 면 장소를 이어받을 수 없어 전체를 다시 짠다 */
    record Merged(ItineraryRequest request, Region region) {
    }

    private static final Pattern WIDER = Pattern.compile("전체|넓|전역");
    private static final Pattern ALSO = Pattern.compile("도\\s|까지|추가|넣|들르|들러|같이|함께");
    private static final Pattern INSTEAD = Pattern.compile("말고|대신|바꿔|바꾸|변경");

    private BaseDraft() {
    }

    static Merged merge(ItineraryRequest r, ItineraryDraft base, RequestNormalizer normalizer) {
        String asked = r.region();
        Region change = Region.SAME;
        String region = base.region() == null ? asked : base.region().name();
        int days = base.days() == null ? 0 : base.days().size();
        List<String> dayRegions = null;
        boolean explicitDays = !empty(r.dayRegions());
        RegionScope scope = blank(asked) || base.region() == null ? null : normalizer.scope(asked);

        if (explicitDays) {
            dayRegions = r.dayRegions();
            change = Region.SAME;
        } else if (base.multiCity() && !Boolean.TRUE.equals(r.rebuild())) {
            List<String> baseNames = base.dayRegions().stream().map(ItineraryDraft.Region::name).toList();
            String noteText = r.refineNote() == null ? "" : r.refineNote();
            if (!blank(asked) && scope != null && onlySomeDays(noteText, base)) {
                dayRegions = replaceDays(baseNames, EditNote.of(noteText, baseNames.size()).days(), asked);
                change = Region.EXPANDED;
            } else if (!blank(asked) && scope != null && !onlySomeDays(noteText, base)
                    && INSTEAD.matcher(noteText).find() && !asked.equals(region)) {
                // 전체를 한 도시로 바꾸자는 요청
                region = asked;
                change = Region.CHANGED;
            } else {
                dayRegions = trimForShorten(baseNames, r, noteText);
                change = Region.SAME;
            }
        } else if (scope != null) {
            if (!Boolean.TRUE.equals(r.rebuild()) && base.region() != null
                    && scope.sidoCode() != base.region().sidoCode() && onlySomeDays(r.refineNote(), base) && days > 1) {
                // 둘째 날만 말했는데 dayRegions 없이 다른 시도 region 만 왔으면 말한 일차에만 그 도시를 넣는다
                List<String> baseNames = java.util.Collections.nCopies(days, base.region().name());
                dayRegions = replaceDays(baseNames, EditNote.of(r.refineNote(), days).days(), asked);
                change = Region.EXPANDED;
            } else {
                change = compare(scope, base, r.refineNote());
                boolean union = change == Region.EXPANDED && !scope.gugunCodes().isEmpty()
                        && !scope.gugunCodes().containsAll(codes(base.region()));
                region = union ? region + ", " + asked
                        : change == Region.SAME && !Boolean.TRUE.equals(r.rebuild()) ? region : asked;
            }
        }

        String start = r.startDate();
        String end = r.endDate();
        Integer nights = r.nights();
        boolean resizedByDayRegions = explicitDays && days > 0 && r.dayRegions().size() != days
                && blank(end) && nights == null;
        if (blank(start) && base.startDate() != null) {
            start = base.startDate().toString();
            if (blank(end) && nights == null && !resizedByDayRegions && base.endDate() != null) {
                end = base.endDate().toString();
            }
        }
        if (blank(end) && nights == null && !resizedByDayRegions && days > 0) {
            nights = days - 1;
        }
        String companions = blank(r.companions()) ? base.companions() : r.companions();
        Integer people = people(r, base);
        if (blank(r.companions()) && people != null && people > 1 && companions != null
                && RequestNormalizer.guessPeople(companions) == 1) {
            companions = null; // "혼자"였는데 인원이 늘었다
        }
        String note = r.refineNote();
        String style = r.style();
        if (blank(style)) {
            style = base.style();
        } else if (!style.equals(base.style()) && base.style() != null && onlyPace(style)) {
            // "널널하게"는 여행 테마가 아니라 고칠 내용이다
            note = blank(note) ? style : EditNote.isEase(note) ? note : note + " " + style;
            style = base.style();
        }
        Set<String> avoid = new LinkedHashSet<>(base.avoid() == null ? List.of() : base.avoid());
        avoid.addAll(r.avoid() == null ? List.of() : r.avoid());
        FoodAvoid.fromNote(note).stream().filter(food -> avoid.stream().noneMatch(a -> a.contains(food)))
                .forEach(avoid::add);
        List<String> wants = r.wants();
        String want = empty(wants) && empty(r.places()) ? WantFinder.fromNote(note) : null;
        if (want != null) {
            wants = List.of(want);
        }
        return new Merged(new ItineraryRequest(region, start, end, people, companions, style, r.baseDraftId(), note,
                r.places(), nights, blank(r.transport()) ? base.transport() : r.transport(), wants,
                avoid.isEmpty() ? r.avoid() : List.copyOf(avoid), r.rebuild(), dayRegions), change);
    }

    /** 말한 일차(1부터)의 도시 이름만 바꾼 사본 */
    private static List<String> replaceDays(List<String> baseNames, Set<Integer> targetDays, String newRegion) {
        List<String> out = new ArrayList<>(baseNames);
        for (int d : targetDays) {
            if (d >= 1 && d <= out.size()) {
                out.set(d - 1, newRegion);
            }
        }
        return List.copyOf(out);
    }

    /** 여러 도시 초안의 일수를 줄일 때 dayRegions 도 함께 줄여 RequestNormalizer 가 일수를 덮어쓰지 않게 한다 */
    private static List<String> trimForShorten(List<String> baseNames, ItineraryRequest r, String note) {
        if (r.nights() == null || r.nights() < 0) {
            return baseNames;
        }
        int keep = r.nights() + 1;
        int over = baseNames.size() - keep;
        if (over <= 0) {
            return baseNames;
        }
        Set<Integer> drop = EditNote.of(note, baseNames.size()).dropped();
        List<String> out = new ArrayList<>(baseNames);
        for (int d = out.size(); d >= 1; d--) {
            if (drop.size() == over ? drop.contains(d) : d > keep) {
                out.remove(d - 1);
            }
        }
        return List.copyOf(out);
    }

    /** 말하지 않았으면 기존 인원. AI 가 습관처럼 넣는 2명("한 명이 못 먹어"를 잘못 읽은 1명)은 고칠 내용에 인원 이야기가 없으면 믿지 않는다 */
    private static Integer people(ItineraryRequest r, ItineraryDraft base) {
        if (base.people() < 1) {
            return r.people();
        }
        boolean given = r.people() != null && r.people() >= 1;
        if (given && !(r.people() <= 2 && !blank(r.refineNote()) && !EditNote.mentionsPeople(r.refineNote()))) {
            return r.people();
        }
        if (!blank(r.companions()) && !r.companions().equals(base.companions())) {
            int guess = RequestNormalizer.guessPeople(r.companions());
            // 새 동행과 기존 인원이 맞지 않을 때만(혼자 ↔ 여럿) 동행으로 다시 어림한다
            if ((guess == 1) != (base.people() == 1) || (guess > 2 && base.people() < guess)) {
                return given ? r.people() : null;
            }
        }
        return base.people();
    }

    static Region compare(RegionScope asked, ItineraryDraft base, String note) {
        if (asked.sidoCode() != base.region().sidoCode()) {
            return Region.CHANGED;
        }
        List<Integer> had = codes(base.region());
        List<Integer> now = asked.gugunCodes();
        String text = note == null ? "" : note;
        if (now.isEmpty()) {
            return !had.isEmpty() && WIDER.matcher(text).find() ? Region.EXPANDED : Region.SAME;
        }
        if (had.isEmpty() || had.containsAll(now)) {
            return Region.SAME;
        }
        if (now.stream().anyMatch(had::contains)) {
            return Region.EXPANDED;
        }
        // "속초도 들르고 싶어", "둘째 날은 속초로" 는 있던 지역을 버리자는 말이 아니다
        return ALSO.matcher(text).find() && !INSTEAD.matcher(text).find() || onlySomeDays(text, base) ? Region.EXPANDED
                : Region.CHANGED;
    }

    /** 일부 날만 말했는지 */
    static boolean onlySomeDays(String note, ItineraryDraft base) {
        int count = base.days() == null ? 0 : base.days().size();
        Set<Integer> days = EditNote.of(note, count).days();
        return !days.isEmpty() && days.size() < count;
    }

    static List<Integer> codes(ItineraryDraft.Region region) {
        if (region.gugunCodes() != null) {
            return region.gugunCodes();
        }
        return region.gugunCode() == null ? List.of() : List.of(region.gugunCode());
    }

    /** 기존 가정 중 이번에 말한 값과 상관없는 것만 남기고 새 가정을 더한다 */
    static List<String> assumptions(ItineraryDraft base, ItineraryRequest asked, NormalizedRequest req, Region change) {
        List<String> out = new ArrayList<>();
        boolean period = asked.nights() != null || !blank(asked.endDate());
        for (String a : base.assumptions() == null ? List.<String>of() : base.assumptions()) {
            boolean stale = a.contains("명으로 가정") && (req.people() != base.people()
                    || asked.people() != null && EditNote.mentionsPeople(asked.refineNote()))
                    || a.contains("속도로 가정") && !Objects.equals(req.style(), base.style())
                    || a.equals(RequestNormalizer.UNDATED_ASSUMPTION) && !req.undated()
                    || (a.startsWith("기간을 몰라") || a.startsWith("당일 여행으로")) && period
                    || a.contains("찾지 못해") && change != Region.SAME;
            if (!stale) {
                out.add(a);
            }
        }
        if (req.assumptions() != null) {
            req.assumptions().stream().filter(a -> !out.contains(a)).forEach(out::add);
        }
        return out;
    }

    /** 스타일 칸에 속도 말만 들어 있는지 ("널널하게", "여유로운 여행") */
    private static boolean onlyPace(String style) {
        return EditNote.isEase(style) && !ItineraryTheme.from(style).active();
    }

    private static boolean empty(List<String> list) {
        return list == null || list.isEmpty();
    }

    static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
