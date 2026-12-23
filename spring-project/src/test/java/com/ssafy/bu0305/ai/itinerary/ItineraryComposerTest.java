package com.ssafy.bu0305.ai.itinerary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;
import com.ssafy.bu0305.ai.itinerary.RegionScope.Kind;
import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.mapper.RegionMapper;

class ItineraryComposerTest {

    private static final LocalDate START = LocalDate.of(2026, 12, 1);
    private static final NormalizedRequest REQ = new NormalizedRequest(new RegionScope(6, null, "부산", Kind.METRO_CITY),
            START, START.plusDays(1), 2, null, null, List.of(), null, null, List.of(), false);

    private static CandidatePool pool(Map<LocalDate, ItineraryDraft.Weather> weather) {
        return new CandidatePool(List.of(
                new Candidate(1001, "해운대", 12, 35.1, 129.1, 1, "부산", 90),
                new Candidate(1002, "감천마을", 12, 35.09, 129.0, 2, "부산", 80),
                new Candidate(1003, "돼지국밥집", 39, 35.1, 129.05, 1, "부산", 70)),
                List.of(), List.of(), weather, List.of(), List.of());
    }

    private ItineraryComposer composer(ChatModel model) {
        RegionMapper regionMapper = org.mockito.Mockito.mock(RegionMapper.class);
        org.mockito.Mockito.when(regionMapper.selectGuguns(6)).thenReturn(List.of(gugun(1, "해운대구"), gugun(2, "영도구")));
        return new ItineraryComposer(AiTestSupport.client(model), AiTestSupport.prompts(), AiTestSupport.available(),
                regionMapper);
    }

    private static Gugun gugun(int code, String name) {
        Gugun g = new Gugun();
        g.setSidoCode(6);
        g.setGugunCode(code);
        g.setGugunName(name);
        return g;
    }

    @Test
    void mapsOutputUsingPoolNamesAndDates() {
        String json = """
                {"days":[
                 {"dayNo":1,"items":[
                   {"attractionNo":1001,"time":"10:00","stayMin":90,"reason":"바다예요","indoorAltNo":1002},
                   {"attractionNo":999999,"time":"12:00","stayMin":60,"reason":"모르는 곳","indoorAltNo":null}]},
                 {"dayNo":2,"items":[{"attractionNo":1003,"time":"12:00","stayMin":60,"reason":"점심","indoorAltNo":null}]}]}
                """;
        List<ItineraryDraft.Day> days = composer(AiTestSupport.modelReturning(json)).compose(REQ, pool(Map.of()),
                List.of(), null, null).days();

        assertThat(days).hasSize(2);
        assertThat(days.get(1).date()).isEqualTo(START.plusDays(1));
        assertThat(days.get(0).weather()).isNull();
        ItineraryDraft.Item first = days.get(0).items().get(0);
        assertThat(first.name()).isEqualTo("해운대");
        assertThat(first.contentType()).isEqualTo("관광지");
        assertThat(first.indoorAlt().name()).isEqualTo("감천마을");
        ItineraryDraft.Item unknown = days.get(0).items().get(1);
        assertThat(unknown.attractionNo()).isEqualTo(999999);
        assertThat(unknown.name()).isEmpty();
        assertThat(days.get(1).items().get(0).contentType()).isEqualTo("음식점");
    }

    @Test
    void missing_isParsed_nullBecomesEmpty() {
        String withMissing = "{\"days\":[{\"dayNo\":1,\"items\":[]}],\"missing\":[\"감천문화마을\",\"  \",null,\"국제시장\"]}";
        String without = "{\"days\":[{\"dayNo\":1,\"items\":[]}]}";

        assertThat(composer(AiTestSupport.modelReturning(withMissing)).compose(REQ, pool(Map.of()), List.of(), null,
                null).missing()).containsExactly("감천문화마을", "국제시장");
        assertThat(composer(AiTestSupport.modelReturning(without)).compose(REQ, pool(Map.of()), List.of(), null, null)
                .missing()).isEmpty();
    }

    @Test
    void requestedPlaces_areInPrompt_andMissingRuleToo() {
        NormalizedRequest withPlaces = new NormalizedRequest(REQ.region(), START, START.plusDays(1), 2, null, null,
                List.of(), null, "2일차 국제시장 빼고 감천문화마을 넣어 줘", List.of("감천문화마을", "국제시장"), false);
        ChatModel model = AiTestSupport.modelReturning("{\"days\":[{\"dayNo\":1,\"items\":[]}]}");

        composer(model).compose(withPlaces, pool(Map.of()), List.of(), null, null);

        ArgumentCaptor<Prompt> cap = ArgumentCaptor.forClass(Prompt.class);
        verify(model).call(cap.capture());
        assertThat(cap.getValue().getContents()).contains(", 꼭 넣을 장소: 감천문화마을, 국제시장")
                .contains("그 이름을 missing 에 넣는다");
    }

    @Test
    void noPlaces_noMustIncludeText() {
        ChatModel model = AiTestSupport.modelReturning("{\"days\":[{\"dayNo\":1,\"items\":[]}]}");

        composer(model).compose(REQ, pool(Map.of()), List.of(), null, null);

        ArgumentCaptor<Prompt> cap = ArgumentCaptor.forClass(Prompt.class);
        verify(model).call(cap.capture());
        assertThat(cap.getValue().getContents()).doesNotContain("꼭 넣을 장소:");
    }

    @Test
    void malformedLlmOutput_throwsAiStepException() {
        ItineraryComposer c = composer(AiTestSupport.modelReturning("일정은 이래요: 해운대 가세요"));

        assertThatThrownBy(() -> c.compose(REQ, pool(Map.of()), List.of(), null, null))
                .isInstanceOf(AiStepException.class);
    }

    @Test
    void zeroDays_throwsAiStepException() {
        ItineraryComposer c = composer(AiTestSupport.modelReturning("{\"days\":[]}"));

        assertThatThrownBy(() -> c.compose(REQ, pool(Map.of()), List.of(), null, null))
                .isInstanceOf(AiStepException.class);
    }

    @Test
    void promptContainsOnlyCandidateIds() {
        // 기존 일정(base)에는 후보 밖 번호 7777 이 있다 : 프롬프트 어딘가에는 나오지만 후보 줄에는 없어야 한다
        ItineraryDraft base = new ItineraryDraft("d1", "c1", "t", null, START, START, 2, List.of(), "AI",
                List.of(new ItineraryDraft.Day(1, START, null, List.of(new ItineraryDraft.Item(1, 7777, "외부장소",
                        "관광지", "10:00", 90, "r", null)))),
                List.of(), List.of(), LocalDateTime.now(), false);
        ChatModel model = AiTestSupport.modelReturning("{\"days\":[{\"dayNo\":1,\"items\":[]}]}");
        composer(model).compose(REQ, pool(Map.of()), List.of(), base, null);

        ArgumentCaptor<Prompt> cap = ArgumentCaptor.forClass(Prompt.class);
        verify(model).call(cap.capture());
        String text = cap.getValue().getContents();

        java.util.Set<String> ids = new java.util.HashSet<>();
        for (String line : text.split("\n")) {
            if (line.matches("\\d+\\|[^|]*\\|[^|]*\\|[^|]*")) {
                ids.add(line.substring(0, line.indexOf('|')));
            }
        }
        assertThat(ids).containsExactlyInAnyOrder("1001", "1002", "1003");
        assertThat(text).contains("1001|해운대|관광지|해운대구", "1002|감천마을|관광지|영도구", "1003|돼지국밥집|음식점|해운대구");
        assertThat(text).contains("7777").contains("날씨 정보 없음");
    }

    @Test
    void gugunLabel_nameThenAddrTokenThenDash() {
        java.util.Map<Integer, String> names = java.util.Map.of(1, "해운대구");
        assertThat(ItineraryComposer.gugunLabel(new Candidate(1, "a", 12, 0, 0, 1, "x", 1), names)).isEqualTo("해운대구");
        assertThat(ItineraryComposer.gugunLabel(new Candidate(1, "a", 12, 0, 0, 9, "부산광역시 기장군 일광면 1", 1), names))
                .isEqualTo("기장군");
        assertThat(ItineraryComposer.gugunLabel(new Candidate(1, "a", 12, 0, 0, null, "부산", 1), names)).isEqualTo("-");
        assertThat(ItineraryComposer.gugunLabel(new Candidate(1, "a", 12, 0, 0, null, null, 1), names)).isEqualTo("-");
    }

    @Test
    void promptHasGugunHeaderAndRouteRules() {
        ChatModel model = AiTestSupport.modelReturning("{\"days\":[{\"dayNo\":1,\"items\":[]}]}");
        composer(model).compose(REQ, pool(Map.of()), List.of(), null, null);

        ArgumentCaptor<Prompt> cap = ArgumentCaptor.forClass(Prompt.class);
        verify(model).call(cap.capture());
        assertThat(cap.getValue().getContents()).contains("(attractionNo|이름|유형|구군)")
                .contains("하루는 1~2개 구군 안에서 짜고").contains("되돌아가지 않는 순서");
    }

    @Test
    void baseDraftIncludedWhenRefining() {
        ItineraryDraft base = new ItineraryDraft("d1", "c1", "t", null, START, START, 2, List.of(), "AI",
                List.of(new ItineraryDraft.Day(1, START, null, List.of(new ItineraryDraft.Item(1, 1002, "감천마을",
                        "관광지", "10:00", 90, "r", null)))),
                List.of(), List.of(), LocalDateTime.now(), false);
        NormalizedRequest refine = new NormalizedRequest(REQ.region(), START, START.plusDays(1), 2, null, null,
                List.of(), "d1", "둘째 날은 여유롭게", List.of(), false);
        ChatModel model = AiTestSupport.modelReturning("{\"days\":[{\"dayNo\":1,\"items\":[]}]}");

        composer(model).compose(refine, pool(Map.of()), List.of(), base, "이전 일정이 너무 빡빡했어요");

        ArgumentCaptor<Prompt> cap = ArgumentCaptor.forClass(Prompt.class);
        verify(model).call(cap.capture());
        String text = cap.getValue().getContents();
        assertThat(text).contains("1일차|1002|감천마을|10:00").contains("둘째 날은 여유롭게")
                .contains("이전 일정이 너무 빡빡했어요");
    }

    private static String promptOf(ChatModel model) {
        ArgumentCaptor<Prompt> prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(model).call(prompt.capture());
        return prompt.getValue().getContents();
    }

    @Test
    void edit_asksOnlyForCommands_andShowsBaseCandidatesAndWants() {
        ChatModel model = AiTestSupport.modelReturning("""
                {"edits":[{"op":"ADD","dayNo":1,"newNo":1003,"time":"9:00","stayMin":60,"fixedTime":false,"reason":"저녁이에요"}],
                 "relaxDays":null,"missing":["없는 곳"," "]}
                """);
        ItineraryDraft base = new ItineraryDraft("b", "c", "부산", null, START, START, 2, List.of(), "AI",
                List.of(new ItineraryDraft.Day(1, START, null, List.of(new ItineraryDraft.Item(1, 1002, "감천마을", "관광지", "10:00",
                        90, "r", null, 35.09, 129.0, true)))),
                List.of(), List.of(), LocalDateTime.of(2026, 11, 1, 0, 0), false);
        CandidatePool withWants = new CandidatePool(pool(Map.of()).attractions(), List.of(), List.of(), Map.of(), List.of(),
                List.of(), Map.of("저녁 먹을 데", List.of(1003)));
        NormalizedRequest req = new NormalizedRequest(REQ.region(), START, START.plusDays(1), 2, null, null, List.of(), "b",
                "첫날 저녁에 먹을 데도 넣어줘", List.of(), false, null, List.of("저녁 먹을 데"), List.of("해산물"));

        ItineraryComposer.Edits out = composer(model).edit(req, withWants, List.of(), base);

        assertThat(out.edits()).singleElement().satisfies(e -> {
            assertThat(e.newNo()).isEqualTo(1003);
            assertThat(e.time()).isEqualTo("09:00");
        });
        assertThat(out.relaxDays()).isEmpty();
        assertThat(out.missing()).containsExactly("없는 곳");
        assertThat(promptOf(model)).contains("1일차|10:00 (고정)|90|1002|감천마을|관광지", "1003|돼지국밥집|음식점|해운대구|1일차 ",
                "저녁 먹을 데 (후보 1003)", "추가 요청: 첫날 저녁에 먹을 데도 넣어줘", "빼야 할 음식: 해산물", "2일차|비어 있음", "일정 전체를 다시 쓰지 말고")
                .doesNotContain("1002|감천마을|관광지|영도구"); // 이미 있는 곳은 후보에 다시 적지 않는다
    }

    @Test
    void edit_failure_isAiStepException() {
        ItineraryDraft base = new ItineraryDraft("b", "c", "부산", null, START, START, 2, List.of(), "AI", List.of(), List.of(),
                List.of(), null, false);
        assertThatThrownBy(() -> composer(AiTestSupport.modelReturning("죄송해요")).edit(REQ, pool(Map.of()), List.of(), base))
                .isInstanceOf(AiStepException.class);
    }

    @Test
    void compose_tellsWantsAndAvoid() {
        ChatModel model = AiTestSupport.modelReturning("{\"days\":[{\"dayNo\":1,\"items\":[]}],\"missing\":[]}");
        CandidatePool withWants = new CandidatePool(pool(Map.of()).attractions(), List.of(), List.of(), Map.of(), List.of(),
                List.of(), Map.of("애월 카페", List.of(1003)));
        NormalizedRequest req = new NormalizedRequest(REQ.region(), START, START, 2, null, "먹방", List.of(), null, null, List.of(),
                false, null, List.of("애월 카페"), List.of("해산물"));

        composer(model).compose(req, withWants, List.of(), null, null);

        assertThat(promptOf(model)).contains("종류로 부탁한 곳: 애월 카페 (후보 1003)", "빼야 할 음식: 해산물", "음식점·카페·시장을 합쳐 3곳 이상");
    }
}
