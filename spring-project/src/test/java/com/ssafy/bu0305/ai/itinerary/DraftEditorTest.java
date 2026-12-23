package com.ssafy.bu0305.ai.itinerary;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;
import com.ssafy.bu0305.ai.itinerary.ItineraryComposer.EditOp;
import com.ssafy.bu0305.ai.itinerary.RegionScope.Kind;

class DraftEditorTest {

    private static final LocalDate D = LocalDate.of(2027, 1, 16);
    private static final NormalizedRequest REQ = new NormalizedRequest(new RegionScope(6, null, "부산", Kind.METRO_CITY), D,
            D.plusDays(1), 2, null, "보통", List.of(), null, null, List.of(), false, "CAR");

    private static Candidate at(int no, String name, int type, double lat) {
        return new Candidate(no, name, type, lat, 129.0, 1, "부산", 0);
    }

    private static ItineraryDraft.Item item(int seq, int no, String name, String type, String time, int stay, boolean fixed) {
        return new ItineraryDraft.Item(seq, no, name, type, time, stay, "이유", null, 35.0 + no * 0.001, 129.0, fixed);
    }

    private static ItineraryDraft.Item sight(int seq, int no, String time) {
        return item(seq, no, "명소" + no, "관광지", time, 90, false);
    }

    private static ItineraryDraft.Day day(int no, ItineraryDraft.Item... items) {
        return new ItineraryDraft.Day(no, D.plusDays(no - 1), null, List.of(items));
    }

    private static CandidatePool pool(Candidate... c) {
        return new CandidatePool(List.of(c), List.of(), List.of(), Map.of(), List.of(), List.of());
    }

    private static DraftEditor editor(String note, CandidatePool pool, List<String> keep, ItineraryDraft.Day... days) {
        return new DraftEditor(List.of(days), pool, EditNote.of(note, days.length), REQ, keep);
    }

    private static List<Integer> nos(ItineraryDraft.Day d) {
        return d.items().stream().map(ItineraryDraft.Item::attractionNo).toList();
    }

    private static EditOp add(int day, int no, String time) {
        return new EditOp("ADD", day, null, no, null, time, 60, false, "좋아요");
    }

    @Test
    void 추가해도_다른_곳은_같은_객체로_남고_겹치는_뒤쪽만_밀린다() {
        ItineraryDraft.Day one = day(1, sight(1, 1, "10:00"), sight(2, 2, "14:00"), sight(3, 3, "18:00"));
        ItineraryDraft.Day two = day(2, sight(1, 4, "10:00"));
        DraftEditor e = editor("첫날 점심 넣어줘", pool(at(50, "밥상", 39, 35.001)), List.of(), one, two);

        e.apply(List.of(add(1, 50, "12:00")), List.of(), true);
        List<ItineraryDraft.Day> out = e.result(D);

        assertThat(nos(out.get(0))).containsExactly(1, 50, 2, 3);
        assertThat(out.get(0).items()).extracting(ItineraryDraft.Item::time).containsExactly("10:00", "12:00", "14:00", "18:00");
        assertThat(out.get(1)).isEqualTo(two);
        assertThat(e.changes()).contains("더한 곳: 1일차 12:00 밥상", "그대로 둔 곳 4곳").doesNotContain("시각이 바뀐 곳", "뺀 곳");
    }

    @Test
    void 말하지_않은_날과_장소를_건드리는_명령은_버린다() {
        ItineraryDraft.Day one = day(1, sight(1, 1, "10:00"), sight(2, 2, "14:00"));
        ItineraryDraft.Day two = day(2, sight(1, 3, "10:00"), sight(2, 4, "14:00"));
        DraftEditor e = editor("둘째 날 카페 넣어줘", pool(at(50, "바다카페", 39, 35.003), at(51, "다른 명소", 12, 35.0)), List.of(), one,
                two);

        e.apply(List.of(new EditOp("REMOVE", 1, 1, null, null, null, null, null, null),
                new EditOp("REPLACE", 2, 3, 51, null, null, null, null, null),
                new EditOp("MOVE", null, 2, null, 2, null, null, null, null),
                new EditOp("TIME", 1, 2, null, null, "20:00", null, null, null),
                new EditOp("DELETE_ALL", 1, null, null, null, null, null, null, null), add(2, 50, "15:45")), List.of(), true);

        List<ItineraryDraft.Day> out = e.result(D);
        assertThat(out.get(0)).isEqualTo(one);
        assertThat(nos(out.get(1))).containsExactly(3, 4, 50);
    }

    @Test
    void 이름을_말한_곳은_빼고_옮길_수_있다() {
        ItineraryDraft.Day one = day(1, sight(1, 1, "10:00"), sight(2, 2, "14:00"));
        ItineraryDraft.Day two = day(2, sight(1, 3, "10:00"));
        DraftEditor e = editor("명소1은 빼고 명소2는 둘째 날로 옮겨줘", pool(), List.of(), one, two);

        e.apply(List.of(new EditOp("REMOVE", 1, 1, null, null, null, null, null, null),
                new EditOp("MOVE", 1, 2, null, 2, "14:00", null, null, null)), List.of(), false);

        List<ItineraryDraft.Day> out = e.result(D);
        assertThat(out.get(0).items()).isEmpty();
        assertThat(nos(out.get(1))).containsExactly(3, 2);
        assertThat(e.changes()).contains("뺀 곳: 1일차 명소1", "옮긴 곳: 명소2 → 2일차 14:00");
    }

    @Test
    void 고정_시각은_새_장소_때문에_밀리지_않는다() {
        ItineraryDraft.Day one = day(1, sight(1, 1, "10:00"), item(2, 2, "공연", "문화시설", "12:00", 90, true));
        DraftEditor e = editor("카페 넣어줘", pool(at(50, "바다카페", 39, 35.001)), List.of(), one);

        e.apply(List.of(add(1, 50, "11:30")), List.of(), true);

        ItineraryDraft.Day out = e.result(D).getFirst();
        assertThat(out.items()).filteredOn(it -> it.attractionNo() == 2).first()
                .satisfies(it -> assertThat(it.time()).isEqualTo("12:00"));
        assertThat(nos(out)).contains(1, 2, 50);
    }

    @Test
    void 시간이_없으면_새_장소를_포기하고_있던_곳은_지킨다() {
        List<ItineraryDraft.Item> full = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            full.add(item(i + 1, i + 1, "명소" + (i + 1), "관광지", String.format("%02d:00", 9 + i), 60, true));
        }
        ItineraryDraft.Day one = new ItineraryDraft.Day(1, D, null, full);
        DraftEditor e = editor("전시관 넣어줘", pool(at(50, "전시관", 14, 35.001)), List.of(), one);

        e.apply(List.of(add(1, 50, "13:00")), List.of(), true);

        assertThat(e.result(D).getFirst()).isEqualTo(one);
        assertThat(e.changes()).isEmpty();
        assertThat(e.warnings()).containsExactly("1일차에 시간이 부족해 전시관을(를) 넣지 못했어요");
    }

    @Test
    void 느슨하게_하면_네_곳_이하로_줄고_부탁받은_곳과_식사는_남는다() {
        ItineraryDraft.Day one = day(1, sight(1, 1, "09:00"), sight(2, 2, "10:40"), item(3, 3, "점심집", "음식점", "12:20", 60, false),
                sight(4, 4, "13:30"), sight(5, 5, "15:10"), sight(6, 6, "16:50"), item(7, 7, "저녁집", "음식점", "18:30", 60, false),
                item(8, 8, "숙소", "숙박", "20:30", 60, false));
        DraftEditor e = editor("널널하게", pool(), List.of("명소5"), one);

        e.relax(Set.of(1));

        ItineraryDraft.Day out = e.result(D).getFirst();
        assertThat(nos(out)).hasSize(5).contains(3, 5, 7, 8); // 방문 4곳 + 숙소
        assertThat(e.changes()).contains("1일차 방문 장소 7곳→4곳");
    }

    /** 실서버에서 "둘째날 널널하게"에 불국사와 동궁과 월지가 빠지고 보문호·보문단지만 남았던 일정 */
    @Test
    void 느슨하게_해도_대표_명소는_남기고_덜_알려진_곳부터_뺀다() {
        ItineraryDraft.Day one = day(1, item(1, 1, "경주 불국사 [유네스코 세계유산]", "관광지", "09:00", 120, false),
                item(2, 2, "내류사", "음식점", "12:00", 60, false), item(3, 3, "경주 동궁과 월지", "관광지", "13:55", 75, false),
                item(4, 4, "보문호", "관광지", "15:40", 60, false), item(5, 5, "경주 보문관광단지", "관광지", "16:55", 75, false),
                item(6, 6, "보문민속식당", "음식점", "18:15", 60, false));
        CandidatePool where = pool(spot(1, 35.7893, 129.3318, 12), spot(2, 35.7854, 129.3287, 39), spot(3, 35.8352, 129.2284, 12),
                spot(4, 35.8443, 129.2767, 12), spot(5, 35.8437, 129.2870, 12), spot(6, 35.8449, 129.2879, 39));
        DraftEditor e = editor("널널하게", where, List.of(), one);

        e.mustSee(List.of(1, 3));
        e.apply(List.of(remove(1, 1), remove(1, 3)), List.of(), false); // AI 가 명소를 빼라고 해도 듣지 않는다
        e.relax(Set.of(1));

        assertThat(nos(e.result(D).getFirst())).containsExactly(1, 2, 3, 6);
    }

    @Test
    void 볼거리가_모두_대표_명소면_그중에서_줄인다() {
        ItineraryDraft.Day one = day(1, sight(1, 1, "10:00"), sight(2, 2, "13:00"), sight(3, 3, "15:00"));
        DraftEditor e = editor("널널하게", pool(), List.of(), one);

        e.mustSee(List.of(1, 2, 3));
        e.relax(Set.of(1));

        assertThat(e.result(D).getFirst().items()).hasSize(2);
    }

    private static Candidate spot(int no, double lat, double lng, int type) {
        return new Candidate(no, "장소" + no, type, lat, lng, 2, "경주", 0);
    }

    private static EditOp remove(int day, int no) {
        return new EditOp("REMOVE", day, no, null, null, null, null, false, null);
    }

    @Test
    void 원래_네_곳_이하면_한_곳만_줄인다() {
        ItineraryDraft.Day one = day(1, sight(1, 1, "10:00"), sight(2, 2, "13:00"), sight(3, 3, "15:00"));
        DraftEditor e = editor("널널하게", pool(), List.of(), one);

        e.relax(Set.of(1));

        assertThat(e.result(D).getFirst().items()).hasSize(2);
    }

    @Test
    void 대신할_식당이_없으면_빼고_알린다() {
        NormalizedRequest noSea = new NormalizedRequest(REQ.region(), D, D, 2, null, "보통", List.of(), null, null, List.of(),
                false, "CAR", List.of(), List.of("해산물"));
        DraftEditor e = new DraftEditor(List.of(day(1, sight(1, 1, "10:00"), item(2, 2, "바다횟집", "음식점", "12:00", 60, false))),
                pool(at(60, "멍게마을", 39, 35.002)), EditNote.of("해산물 빼줘", 1), noSea, List.of());

        e.replaceAvoided(c -> List.of());

        assertThat(nos(e.result(D).getFirst())).containsExactly(1);
        assertThat(e.warnings()).containsExactly("1일차 바다횟집 대신 넣을 식당을 찾지 못해 뺐어요");
    }

    @Test
    void 기간을_줄이면_뒤에서부터_빼고_말한_날이_있으면_그날을_뺀다() {
        ItineraryDraft.Day one = day(1, sight(1, 1, "10:00"), item(2, 9, "숙소", "숙박", "20:30", 60, false));
        ItineraryDraft.Day two = day(2, sight(1, 2, "10:00"));
        DraftEditor last = editor("하루 줄여줘", pool(), List.of(), one, two);
        last.dropDays(1);
        last.fixLodging();
        assertThat(nos(last.result(D).getFirst())).containsExactly(1);

        DraftEditor first = editor("첫날은 빼줘", pool(), List.of(), one, two);
        first.dropDays(1);
        List<ItineraryDraft.Day> out = first.result(D);
        assertThat(out).hasSize(1);
        assertThat(out.getFirst().dayNo()).isEqualTo(1);
        assertThat(out.getFirst().date()).isEqualTo(D);
        assertThat(nos(out.getFirst())).containsExactly(2);
    }
}
