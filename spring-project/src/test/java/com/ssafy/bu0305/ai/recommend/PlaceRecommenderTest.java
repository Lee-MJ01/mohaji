package com.ssafy.bu0305.ai.recommend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.io.ByteArrayResource;

import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.ai.prompt.Prompts;
import com.ssafy.bu0305.ai.recommend.PlaceRecommender.AiOut;
import com.ssafy.bu0305.ai.recommend.PlaceRecommender.AiPick;
import com.ssafy.bu0305.ai.recommend.PlaceRecommender.QueryHints;
import com.ssafy.bu0305.ai.recommend.RecommendResponse.Kind;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.dto.Sido;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.mapper.RegionMapper;

class PlaceRecommenderTest {

    @Test
    void joinedPlaceNamesKeepBothAreasInTheCandidateSearch() {
        AttractionMapper mapper = mock(AttractionMapper.class);
        RegionMapper regions = mock(RegionMapper.class);
        Sido busan = new Sido();
        busan.setSidoCode(6);
        busan.setSidoName("부산");
        Gugun haeundae = new Gugun();
        haeundae.setGugunCode(16);
        haeundae.setGugunName("해운대구");
        when(regions.selectSidos()).thenReturn(List.of(busan));
        when(regions.selectGuguns(6)).thenReturn(List.of(haeundae));
        var recommender = new PlaceRecommender(mapper, regions, null, PROMPTS,
                new AiProperties("", "gpt-test", 500, 5, 10), FIXED_CLOCK, Duration.ofSeconds(8), DIRECT);

        recommender.recommend(new RecommendRequest("부산 해운대·광안리에서 바다 보며 조용히 산책할 곳",
                "attractions", null, null, null, null, null, List.of(), null, 6));

        verify(mapper).selectRecommendCandidates(eq(6), eq(null), eq(null), eq(null), eq(null), eq(null),
                eq(List.of(12)), eq(List.of("해운대", "광안리", "바다", "해변", "해수욕장", "해안", "오션", "산책")),
                any(), eq(null), eq(null), anyInt(), eq(120));
        verify(mapper).selectRecommendCandidates(eq(6), eq(null), eq(null), eq(null), eq(null), eq(null),
                eq(List.of(12)), eq(List.of("광안리")), any(), eq(null), eq(null), anyInt(), eq(6));
    }

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-08T09:00:00Z"),
            ZoneId.of("Asia/Seoul"));
    private static final Prompts PROMPTS = new Prompts(
            new ByteArrayResource(new byte[0]), new ByteArrayResource(new byte[0]),
            new ByteArrayResource(new byte[0]), new ByteArrayResource(new byte[0]));
    private static final Executor DIRECT = Runnable::run;

    private static Attraction attraction(int no, String title, int typeId, String typeName, String sido, String gugun,
            double lat, double lng, String overview) {
        Attraction a = new Attraction();
        a.setNo(no);
        a.setTitle(title);
        a.setContentTypeId(typeId);
        a.setContentTypeName(typeName);
        a.setAreaCode(6);
        a.setSiGunGuCode(1);
        a.setSidoName(sido);
        a.setGugunName(gugun);
        a.setFirstImage1("https://example.com/" + no + ".jpg");
        a.setAddr1(sido + " " + gugun + " 어딘가");
        a.setLatitude(lat);
        a.setLongitude(lng);
        a.setOverview(overview);
        return a;
    }

    private static RecommendRequest req(String query) {
        return new RecommendRequest(query, "attractions", 6, null, null, null, null, List.of(), null, 6);
    }

    private static ChatClient mockChatClient(AiOut out, RuntimeException fail) {
        ChatClient client = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec spec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec call = mock(ChatClient.CallResponseSpec.class);
        when(client.prompt()).thenReturn(spec);
        when(spec.user(any(Consumer.class))).thenReturn(spec);
        when(spec.call()).thenReturn(call);
        if (fail != null) {
            when(call.entity(AiOut.class)).thenThrow(fail);
        } else {
            when(call.entity(AiOut.class)).thenReturn(out);
        }
        return client;
    }

    @ParameterizedTest
    @CsvSource({
            "2일차 점심 먹을 곳, 39, false, ''",
            "해운대 맛집 추천, 39, false, ''",
            "저녁 식당 어디가 좋을까, 39, false, ''",
            "숙소 추천해 줘, 32, false, ''",
            "조용히 잘 곳 찾아줘, 32, false, ''",
            "바다 보이는 카페, 39, true, 카페",
            "비 오는 날 실내, 14, false, 실내",
            "야경 명소, 12, false, 야경",
            "조용한 산책길, 12, false, 산책",
            "숙소 근처 야경, 12, false, 야경"
    })
    void extractHints_tableDriven(String query, int expectedType, boolean expectedCafe, String expectedKeyword) {
        QueryHints hints = PlaceRecommender.extractHints(query);

        assertThat(hints.contentTypeIds()).contains(expectedType);
        assertThat(hints.cafe()).isEqualTo(expectedCafe);
        if (!expectedKeyword.isEmpty()) {
            assertThat(hints.keywords()).contains(expectedKeyword);
        }
    }

    @Test
    void extractHints_lodgingNearNight_doesNotIncludeLodgingType_andBusanDoesNotMatchMountain() {
        QueryHints nightHints = PlaceRecommender.extractHints("숙소 근처 야경");
        assertThat(nightHints.contentTypeIds()).containsExactly(12);

        QueryHints busanCafe = PlaceRecommender.extractHints("부산 바다 보이는 카페");
        assertThat(busanCafe.contentTypeIds()).containsExactly(39);
        assertThat(busanCafe.cafe()).isTrue();
        assertThat(busanCafe.keywords()).contains("카페", "바다").doesNotContain("산");
    }

    @Test
    void aiPicks_stripsOutOfCandidateNumbers_andDuplicates() {
        AttractionMapper mapper = mock(AttractionMapper.class);
        RegionMapper regionMapper = mock(RegionMapper.class);
        Attraction a1 = attraction(101, "오션뷰 카페", 39, "음식점", "부산", "해운대구", 35.16, 129.16, "바다가 보이는 카페");
        Attraction a2 = attraction(102, "광안리 카페", 39, "음식점", "부산", "수영구", 35.15, 129.12, "광안대교가 보이는 커피숍");
        when(mapper.selectRecommendCandidates(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), anyInt(), anyInt())).thenReturn(List.of(a1, a2));

        AiOut out = new AiOut("PLACE", "바다가 잘 보이는 카페를 골랐어요 ✨", List.of(
                new AiPick(99999, "지어낸 장소예요"),
                new AiPick(101, "해운대 바다를 보며 쉬기 좋아요."),
                new AiPick(101, "중복 번호예요"),
                new AiPick(102, "광안대교 전망이 멋져요.")));
        ChatClient client = mockChatClient(out, null);
        AiProperties props = new AiProperties("test-key", "gpt-test", 500, 5, 10);

        PlaceRecommender recommender = new PlaceRecommender(mapper, regionMapper, client, PROMPTS, props, FIXED_CLOCK,
                Duration.ofSeconds(8), DIRECT);
        RecommendResponse res = recommender.recommend(req("바다 보이는 카페"));

        assertThat(res.ai()).isTrue();
        assertThat(res.message()).contains("골랐어요");
        assertThat(res.items()).extracting(RecommendResponse.Pick::attractionNo).containsExactly(101, 102);
        assertThat(res.items().get(0).reason()).isEqualTo("해운대 바다를 보며 쉬기 좋아요.");
    }

    @Test
    void aiPicks_allOutsideCandidates_fallsBackToRules() {
        AttractionMapper mapper = mock(AttractionMapper.class);
        RegionMapper regionMapper = mock(RegionMapper.class);
        Attraction a1 = attraction(101, "감천문화마을", 12, "관광지", "부산", "사하구", 35.09, 129.01, "야경이 예쁜 마을");
        when(mapper.selectRecommendCandidates(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), anyInt(), anyInt())).thenReturn(List.of(a1));

        AiOut out = new AiOut("PLACE", "추천해요", List.of(new AiPick(77777, "없는 번호")));
        ChatClient client = mockChatClient(out, null);
        AiProperties props = new AiProperties("test-key", "gpt-test", 500, 5, 10);

        PlaceRecommender recommender = new PlaceRecommender(mapper, regionMapper, client, PROMPTS, props, FIXED_CLOCK,
                Duration.ofSeconds(8), DIRECT);
        RecommendResponse res = recommender.recommend(req("야경 명소"));

        assertThat(res.ai()).isFalse();
        assertThat(res.message()).isEqualTo(PlaceRecommender.FALLBACK_MESSAGE);
        assertThat(res.items()).extracting(RecommendResponse.Pick::attractionNo).containsExactly(101);
        assertThat(res.items().get(0).reason()).isEqualTo("관광지 · 사하구");
    }

    @Test
    void aiFailure_fallsBackToRulePicksWithFactReason() {
        AttractionMapper mapper = mock(AttractionMapper.class);
        RegionMapper regionMapper = mock(RegionMapper.class);
        Attraction a1 = attraction(201, "부산시립미술관", 14, "문화시설", "부산", "해운대구", 35.16, 129.13, "실내 전시");
        when(mapper.selectRecommendCandidates(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), anyInt(), anyInt())).thenReturn(List.of(a1));

        ChatClient client = mockChatClient(null, new RuntimeException("LLM error"));
        AiProperties props = new AiProperties("test-key", "gpt-test", 500, 5, 10);

        PlaceRecommender recommender = new PlaceRecommender(mapper, regionMapper, client, PROMPTS, props, FIXED_CLOCK,
                Duration.ofSeconds(8), DIRECT);
        RecommendResponse res = recommender.recommend(req("비 오는 날 실내"));

        assertThat(res.ai()).isFalse();
        assertThat(res.message()).isEqualTo(PlaceRecommender.FALLBACK_MESSAGE);
        assertThat(res.items()).hasSize(1);
        assertThat(res.items().get(0).reason()).isEqualTo("문화시설 · 해운대구");
    }

    @Test
    void aiTimeout_fallsBackToRules() {
        AttractionMapper mapper = mock(AttractionMapper.class);
        RegionMapper regionMapper = mock(RegionMapper.class);
        Attraction a1 = attraction(301, "태종대", 12, "관광지", "부산", "영도구", 35.05, 129.08, "바다 절벽");
        when(mapper.selectRecommendCandidates(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), anyInt(), anyInt())).thenReturn(List.of(a1));

        ChatClient client = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec spec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec call = mock(ChatClient.CallResponseSpec.class);
        when(client.prompt()).thenReturn(spec);
        when(spec.user(any(Consumer.class))).thenReturn(spec);
        when(spec.call()).thenReturn(call);
        when(call.entity(AiOut.class)).thenAnswer(inv -> {
            Thread.sleep(300);
            return new AiOut("PLACE", "늦은 응답", List.of(new AiPick(301, "느려요")));
        });

        AiProperties props = new AiProperties("test-key", "gpt-test", 500, 5, 10);
        var exec = Executors.newSingleThreadExecutor();
        try {
            PlaceRecommender recommender = new PlaceRecommender(mapper, regionMapper, client, PROMPTS, props,
                    FIXED_CLOCK, Duration.ofMillis(40), exec);
            RecommendResponse res = recommender.recommend(req("바다 산책"));

            assertThat(res.ai()).isFalse();
            assertThat(res.message()).isEqualTo(PlaceRecommender.FALLBACK_MESSAGE);
            assertThat(res.items()).extracting(RecommendResponse.Pick::attractionNo).containsExactly(301);
        } finally {
            exec.shutdownNow();
        }
    }

    @Test
    void noApiKey_skipsAiAndUsesRuleOrderWithNearAndExclude() {
        AttractionMapper mapper = mock(AttractionMapper.class);
        RegionMapper regionMapper = mock(RegionMapper.class);
        ChatClient client = mock(ChatClient.class);
        Attraction excluded = attraction(401, "이미 담은 식당", 39, "음식점", "부산", "해운대구", 35.16, 129.16, "맛집");
        Attraction far = attraction(402, "먼 식당", 39, "음식점", "부산", "기장군", 35.30, 129.25, "점심");
        Attraction near = attraction(403, "가까운 식당", 39, "음식점", "부산", "해운대구", 35.161, 129.161, "점심");
        when(mapper.selectRecommendCandidates(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), anyInt(), anyInt())).thenReturn(List.of(excluded, far, near));

        AiProperties props = new AiProperties("", "gpt-test", 500, 5, 10);
        PlaceRecommender recommender = new PlaceRecommender(mapper, regionMapper, client, PROMPTS, props, FIXED_CLOCK,
                Duration.ofSeconds(8), DIRECT);
        RecommendRequest r = new RecommendRequest("2일차 점심", "editor", 6, null, null, 35.16, 129.16, List.of(401),
                "부산 2박 3일", 6);
        RecommendResponse res = recommender.recommend(r);

        verifyNoInteractions(client);
        assertThat(res.ai()).isFalse();
        assertThat(res.items()).extracting(RecommendResponse.Pick::attractionNo).containsExactly(403, 402);
    }

    @Test
    void queryRegionName_setsSidoCodeAndIgnoresViewportBounds() {
        AttractionMapper mapper = mock(AttractionMapper.class);
        RegionMapper regionMapper = mock(RegionMapper.class);
        Sido busan = new Sido();
        busan.setSidoCode(6);
        busan.setSidoName("부산광역시");
        when(regionMapper.selectSidos()).thenReturn(List.of(busan));
        when(regionMapper.selectGuguns(6)).thenReturn(List.of());
        Attraction cafe = attraction(501, "송정 바다 카페", 39, "음식점", "부산광역시", "해운대구", 35.18, 129.20, "오션뷰 카페");
        when(mapper.selectRecommendCandidates(eq(6), eq(null), eq(null), eq(null), eq(null), eq(null), any(), any(),
                any(), any(), any(), anyInt(), anyInt())).thenReturn(List.of(cafe));

        AiProperties props = new AiProperties("", "gpt-test", 500, 5, 10);
        PlaceRecommender recommender = new PlaceRecommender(mapper, regionMapper, null, PROMPTS, props, FIXED_CLOCK,
                Duration.ofSeconds(8), DIRECT);
        RecommendRequest r = new RecommendRequest("부산 바다 보이는 카페", "attractions", null, null,
                new RecommendRequest.Bounds(37.4, 37.7, 126.8, 127.1), null, null, List.of(), null, 6);
        RecommendResponse res = recommender.recommend(r);

        assertThat(res.items()).extracting(RecommendResponse.Pick::attractionNo).containsExactly(501);
        verify(mapper).selectRecommendCandidates(eq(6), eq(null), eq(null), eq(null), eq(null), eq(null),
                eq(List.of(39)), any(), any(), eq(null), eq(null), anyInt(), eq(120));
    }

    private static final AiProperties NO_KEY = new AiProperties("", "gpt-test", 500, 5, 10);
    private static final AiProperties WITH_KEY = new AiProperties("test-key", "gpt-test", 500, 5, 10);

    private static AttractionMapper popularPlaces() {
        AttractionMapper mapper = mock(AttractionMapper.class);
        when(mapper.selectRecommendCandidates(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), anyInt(), anyInt())).thenReturn(List.of(
                        attraction(1, "해운대해수욕장", 12, "관광지", "부산", "해운대구", 35.15, 129.16, "넓은 백사장"),
                        attraction(2, "호텔 프렌치코드", 32, "숙박", "부산", "해운대구", 35.16, 129.16, "숙소")));
        return mapper;
    }

    private static RecommendRequest anywhere(String query) {
        return new RecommendRequest(query, "attractions", null, null, null, null, null, List.of(), null, 6);
    }

    private static PlaceRecommender recommender(AttractionMapper mapper, ChatClient client, AiProperties props) {
        return new PlaceRecommender(mapper, mock(RegionMapper.class), client, PROMPTS, props, FIXED_CLOCK,
                Duration.ofSeconds(8), DIRECT);
    }

    @ParameterizedTest
    @CsvSource({ "파이썬으로 정렬 코드 짜 줘, OFF_TOPIC, 여행 관련 질문에만", "삼성전자 주가 알려 줘, OFF_TOPIC, 여행 관련 질문에만",
            "안녕하세요, TALK, 반가워요", "고마워, TALK, 기뻐요" })
    void ruleDecidedQuestions_neverSearchPlacesOrCallAi(String query, Kind kind, String text) {
        AttractionMapper mapper = mock(AttractionMapper.class);
        ChatClient client = mock(ChatClient.class);

        RecommendResponse res = recommender(mapper, client, WITH_KEY).recommend(anywhere(query));

        assertThat(res.kind()).isEqualTo(kind);
        assertThat(res.message()).contains(text);
        assertThat(res.items()).isEmpty();
        verifyNoInteractions(mapper, client);
    }

    @ParameterizedTest
    @CsvSource({ "OFF_TOPIC, OFF_TOPIC, 여행 관련 질문에만", "help, HELP, AI 여행 도우미", "TALK, TALK, 저도 즐거웠어요" })
    void modelSaysNotAPlaceQuestion_showsGuideInsteadOfPopularPlaces(String modelKind, Kind kind, String text) {
        ChatClient client = mockChatClient(new AiOut(modelKind, "저도 즐거웠어요", List.of()), null);

        RecommendResponse res = recommender(popularPlaces(), client, WITH_KEY).recommend(anywhere("된장찌개 끓이는 법"));

        assertThat(res.kind()).isEqualTo(kind);
        assertThat(res.message()).contains(text);
        assertThat(res.items()).isEmpty();
    }

    @Test
    void placeQuestion_modelFindsNothing_stillFallsBackToPlaces() {
        ChatClient client = mockChatClient(new AiOut("PLACE", "", List.of()), null);

        RecommendResponse res = recommender(popularPlaces(), client, WITH_KEY).recommend(anywhere("아이랑 놀 만한 곳"));

        assertThat(res.kind()).isEqualTo(Kind.PLACE);
        assertThat(res.items()).isNotEmpty();
    }

    @Test
    void withoutAi_unknownQuestionAsksBack_butPlaceNameStillWorks() {
        RecommendResponse unknown = recommender(popularPlaces(), null, NO_KEY).recommend(anywhere("된장찌개 끓이는 법"));
        assertThat(unknown.kind()).isEqualTo(Kind.UNCLEAR);
        assertThat(unknown.items()).isEmpty();

        RecommendResponse named = recommender(popularPlaces(), null, NO_KEY).recommend(anywhere("해운대"));
        assertThat(named.kind()).isEqualTo(Kind.PLACE);
        assertThat(named.items()).extracting(RecommendResponse.Pick::attractionNo).containsExactly(1);
    }

    @ParameterizedTest
    @CsvSource({ "오늘 부산 날씨 어때?, HELP", "부산 2박 3일 일정 짜 줘, HELP", "부산까지 KTX로 얼마나 걸려?, HELP",
            "날씨 좋은 날 갈 만한 곳, PLACE", "버스로 가기 좋은 카페, PLACE", "부산 야경 명소, PLACE" })
    void aiFailure_guidesWeatherAndPlanQuestions_butKeepsPlacesForPlaceQuestions(String query, Kind kind) {
        ChatClient client = mockChatClient(null, new IllegalStateException("model down"));

        RecommendResponse res = recommender(popularPlaces(), client, WITH_KEY).recommend(anywhere(query));

        assertThat(res.kind()).isEqualTo(kind);
        assertThat(res.items().isEmpty()).isEqualTo(kind == Kind.HELP);
    }

    @Test
    void aiFailure_onUnknownQuestion_doesNotShowPopularPlaces() {
        ChatClient client = mockChatClient(null, new IllegalStateException("model down"));

        RecommendResponse res = recommender(popularPlaces(), client, WITH_KEY).recommend(anywhere("된장찌개 끓이는 법"));

        assertThat(res.kind()).isEqualTo(Kind.UNCLEAR);
        assertThat(res.items()).isEmpty();
    }
}
