package com.ssafy.bu0305.ai.recommend;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.ssafy.bu0305.ai.agent.KoreanText;
import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.ai.prompt.Prompts;
import com.ssafy.bu0305.ai.recommend.RecommendRequest.Bounds;
import com.ssafy.bu0305.ai.recommend.RecommendResponse.Kind;
import com.ssafy.bu0305.ai.recommend.RecommendResponse.Pick;
import com.ssafy.bu0305.ai.scope.TravelScope;
import com.ssafy.bu0305.ai.scope.TravelScope.Verdict;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.dto.Sido;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.mapper.RegionMapper;
import com.ssafy.bu0305.util.GeoUtil;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

/** 화면 속 AI 장소 추천 : DB 후보 수집 → (AI 키 있으면) LLM 선별 → 실패·키 없음 시 규칙 대체 */
@Slf4j
@Service
public class PlaceRecommender {

    static final int DEFAULT_LIMIT = 6;
    static final int MAX_LIMIT = 10;
    static final int MAX_CANDIDATES = 120;
    static final int MAX_AI_CANDIDATES = 60;
    static final int MAX_OVERVIEW_CHARS = 60;
    static final int MAX_CONTEXT_CHARS = 300;
    static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(8);
    static final String FALLBACK_MESSAGE = "지금은 AI 대신 조건에 맞는 곳을 골랐어요.";
    static final String EMPTY_MESSAGE = "조건에 맞는 곳을 못 찾았어요. 지역을 넓혀 보거나 다르게 물어봐 주세요.";
    static final String THANKS_MESSAGE = "도움이 됐다니 기뻐요! 더 찾고 싶은 곳이 있으면 편하게 말해 주세요 😊";
    static final String TALK_MESSAGE = "반가워요! 지역이나 분위기, 하고 싶은 걸 말해 주면 어울리는 곳을 골라 드릴게요 😊";
    static final String HELP_MESSAGE = "저는 여기서 장소를 골라 드리고 있어요. 날씨나 일정, 준비물 같은 여행 질문은 AI 여행 도우미가 답해 드려요.";
    static final String UNCLEAR_MESSAGE = "어떤 곳을 찾는지 잘 모르겠어요. 지역이나 분위기, 하고 싶은 걸 함께 알려 주세요.";

    private static final List<String> CAFE_KEYWORDS = List.of("카페", "커피", "베이커리", "디저트", "찻집");
    private static final Pattern LODGING_NEAR = Pattern.compile("(숙소|호텔|펜션|리조트|숙박)\\s*(근처|주변|앞|인근)");
    private static final Pattern STANDALONE_MOUNTAIN = Pattern.compile("(?<![가-힣])산(?![가-힣])|등산|산행|오름|산길");
    private static final Pattern THANKS = Pattern.compile("고마|고맙|감사|땡큐|thank", Pattern.CASE_INSENSITIVE);
    private static final Pattern HELP_WORDS = Pattern.compile(
            "날씨|기온|교통|기차|열차|KTX|SRT|버스|일정|예산|경비|준비물|충전소", Pattern.CASE_INSENSITIVE);
    private static final Pattern PLACE_WORDS = Pattern.compile("곳|명소|여행지|관광지|가볼|갈\\s*만한|갈\\s*데|놀러");
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]*>");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern TOKEN_SPLIT = Pattern.compile("[^가-힣a-zA-Z0-9]+");
    private static final Pattern JOINED_TERMS = Pattern.compile("[가-힣]{2,}(?:\\s*·\\s*[가-힣]{2,})+");

    private static final Map<String, String> SIDO_ALIAS = Map.of(
            "경남", "경상남도", "경북", "경상북도",
            "충남", "충청남도", "충북", "충청북도",
            "전남", "전라남도", "전북", "전북특별자치도",
            "전라북도", "전북특별자치도", "강원도", "강원특별자치도");

    private static final Set<String> STOP_WORDS = Set.of(
            "추천", "추천해", "추천해줘", "알려", "알려줘", "찾아", "찾아줘", "골라", "골라줘",
            "좋은", "좋을", "갈만한", "갈곳", "가볼만한", "가기", "먹을", "먹기", "근처", "주변",
            "있는", "보이는", "가는", "하고", "싶어", "싶어요", "어디", "지금", "오늘", "내일",
            "일차", "1일차", "2일차", "3일차", "4일차", "5일차", "에서", "으로", "이랑", "하고싶은");

    /** 질문에서 규칙으로 뽑은 유형·키워드 힌트 */
    record QueryHints(List<Integer> contentTypeIds, List<String> keywords, List<String> rawKeywords, boolean cafe) {
    }

    /** LLM 구조화 출력. kind 는 모델이 다른 값을 써도 실패하지 않게 문자열로 받는다 */
    public record AiOut(String kind, String message, List<AiPick> items) {
    }

    public record AiPick(int attractionNo, String reason) {
    }

    private record RegionHint(Integer sidoCode, Integer gugunCode, boolean fromQuery, Set<String> matchedTokens,
            List<String> areaTerms) {
        private RegionHint(Integer sidoCode, Integer gugunCode, boolean fromQuery, Set<String> matchedTokens) {
            this(sidoCode, gugunCode, fromQuery, matchedTokens, List.of());
        }
    }

    private final AttractionMapper attractionMapper;
    private final RegionMapper regionMapper;
    private final ChatClient chatClient;
    private final Prompts prompts;
    private final AiProperties aiProps;
    private final Clock clock;
    private final Duration timeout;
    private final Executor executor;
    private final ExecutorService ownedExecutor;

    @Autowired
    public PlaceRecommender(AttractionMapper attractionMapper, RegionMapper regionMapper, ChatClient chatClient,
            Prompts prompts, AiProperties aiProps, Clock clock) {
        this(attractionMapper, regionMapper, chatClient, prompts, aiProps, clock, DEFAULT_TIMEOUT,
                Executors.newVirtualThreadPerTaskExecutor(), true);
    }

    /** 테스트용 생성자 : 타임아웃·실행기를 직접 넣는다 */
    PlaceRecommender(AttractionMapper attractionMapper, RegionMapper regionMapper, ChatClient chatClient,
            Prompts prompts, AiProperties aiProps, Clock clock, Duration timeout, Executor executor) {
        this(attractionMapper, regionMapper, chatClient, prompts, aiProps, clock, timeout, executor, false);
    }

    private PlaceRecommender(AttractionMapper attractionMapper, RegionMapper regionMapper, ChatClient chatClient,
            Prompts prompts, AiProperties aiProps, Clock clock, Duration timeout, Executor executor, boolean owned) {
        this.attractionMapper = attractionMapper;
        this.regionMapper = regionMapper;
        this.chatClient = chatClient;
        this.prompts = prompts;
        this.aiProps = aiProps;
        this.clock = clock;
        this.timeout = timeout;
        this.executor = executor;
        this.ownedExecutor = owned && executor instanceof ExecutorService es ? es : null;
    }

    @PreDestroy
    void shutdown() {
        if (ownedExecutor != null) {
            ownedExecutor.shutdown();
        }
    }

    public RecommendResponse recommend(RecommendRequest req) {
        String query = req.query() == null ? "" : req.query().trim();
        Verdict verdict = TravelScope.judge(query);
        if (verdict == Verdict.OFF_TOPIC) {
            return RecommendResponse.notice(Kind.OFF_TOPIC, TravelScope.OFF_TOPIC_MESSAGE, false);
        }
        if (verdict == Verdict.SMALL_TALK) {
            return RecommendResponse.notice(Kind.TALK, THANKS.matcher(query).find() ? THANKS_MESSAGE : TALK_MESSAGE, false);
        }
        int limit = clampLimit(req.limit());
        RegionHint region = resolveRegion(req, query);
        QueryHints hints = extractHints(query, region.matchedTokens());
        Double nearLat = validNear(req.nearLat(), req.nearLng()) ? req.nearLat() : null;
        Double nearLng = nearLat != null ? req.nearLng() : null;

        List<Attraction> candidates = collectCandidates(req, region, hints, nearLat, nearLng, limit);
        if (candidates.isEmpty()) {
            return RecommendResponse.notice(Kind.PLACE, EMPTY_MESSAGE, aiProps.available());
        }
        boolean clear = verdict == Verdict.TRAVEL || region.fromQuery() || !hints.contentTypeIds().isEmpty();
        List<Attraction> ruleCandidates = clear ? candidates : titleMatches(candidates, hints);
        RecommendResponse res = !aiProps.available() || chatClient == null
                ? ruleFallback(ruleCandidates, limit, nearLat, nearLng)
                : pickWithAi(req, query, candidates, ruleCandidates, limit, nearLat, nearLng);
        // AI 답을 못 받아도 날씨·일정 질문에 장소를 늘어놓지 않는다 (서버가 막 켜지면 첫 AI 답이 늦다)
        return !res.ai() && asksForHelp(query, hints)
                ? RecommendResponse.notice(Kind.HELP, HELP_MESSAGE, false) : res;
    }

    private static boolean asksForHelp(String query, QueryHints hints) {
        return hints.contentTypeIds().isEmpty() && HELP_WORDS.matcher(query).find()
                && !PLACE_WORDS.matcher(query).find();
    }

    /** 여행 질문인지 알 수 없을 때 : 질문의 낱말(3글자 이상)이 이름에 들어 있는 곳만 남긴다 */
    private static List<Attraction> titleMatches(List<Attraction> candidates, QueryHints hints) {
        List<String> words = hints.rawKeywords().stream().filter(w -> w.length() >= 3).map(PlaceRecommender::lower).toList();
        return candidates.stream().filter(a -> words.stream().anyMatch(lower(a.getTitle())::contains)).toList();
    }

    /** 질문 문장에서 유형 코드·검색 키워드·카페 여부를 규칙으로 뽑는다 */
    static QueryHints extractHints(String query) {
        return extractHints(query, Set.of());
    }

    static QueryHints extractHints(String query, Set<String> skipTokens) {
        String q = query == null ? "" : query.trim();
        Set<Integer> types = new LinkedHashSet<>();
        Set<String> keywords = joinedTerms(q);
        keywords.removeAll(skipTokens);

        boolean cafe = containsAny(q, "카페", "커피", "디저트", "베이커리", "찻집", "브런치");
        boolean food = containsAny(q, "맛집", "식당", "점심", "저녁", "아침", "먹거리", "음식", "국밥", "횟집", "한식", "분식", "밥집", "먹을");
        String withoutLodgingNear = LODGING_NEAR.matcher(q).replaceAll(" ");
        boolean lodging = containsAny(withoutLodgingNear, "숙소", "잘 곳", "잘곳", "숙박", "호텔", "펜션", "리조트", "게스트하우스", "모텔", "한옥스테이");
        boolean indoor = containsAny(q, "실내", "비 오", "비오", "우천", "장마", "박물관", "미술관", "전시", "아쿠아리움", "쇼핑", "백화점");
        boolean sea = containsAny(q, "바다", "해변", "해수욕장", "오션", "해안", "바닷가");
        boolean night = containsAny(q, "야경", "야간", "불빛", "전망대", "노을", "일몰");
        boolean parkOrWalk = containsAny(q, "공원", "산책", "둘레길", "숲", "계곡", "폭포", "정원", "수목원")
                || STANDALONE_MOUNTAIN.matcher(q).find();
        boolean family = containsAny(q, "아이", "어린이", "가족", "키즈", "체험");

        if (cafe) {
            types.add(39);
            keywords.addAll(List.of("카페", "커피"));
        }
        if (food) {
            types.add(39);
        }
        if (lodging) {
            types.add(32);
        }
        if (indoor) {
            types.add(14);
            types.add(38);
            keywords.addAll(List.of("실내", "박물관", "미술관", "전시", "아쿠아리움"));
        }

        // 바다·산·공원 등이 "바다 보이는 카페"처럼 음식·숙소 수식어로 쓰일 때는 유형을 흐리지 않고 키워드만 더한다
        boolean primaryNonSight = cafe || food || lodging;
        if (sea) {
            if (!primaryNonSight) {
                types.add(12);
            }
            keywords.addAll(List.of("바다", "해변", "해수욕장", "해안", "오션"));
        }
        if (night) {
            types.add(12);
            keywords.addAll(List.of("야경", "전망대", "야간", "타워", "노을"));
        }
        if (parkOrWalk) {
            if (!primaryNonSight) {
                types.add(12);
            }
            if (containsAny(q, "산책", "둘레길")) {
                keywords.addAll(List.of("산책", "둘레길", "공원", "숲", "정원"));
            }
            if (containsAny(q, "공원", "정원", "수목원")) {
                keywords.addAll(List.of("공원", "정원", "수목원"));
            }
            if (containsAny(q, "숲", "계곡", "폭포") || STANDALONE_MOUNTAIN.matcher(q).find()) {
                keywords.addAll(List.of("산", "숲", "계곡", "폭포", "공원"));
            }
        }
        if (family) {
            if (!primaryNonSight) {
                types.add(12);
                types.add(14);
            }
            keywords.addAll(List.of("아이", "어린이", "가족", "체험", "동물원", "아쿠아리움", "박물관"));
        }

        List<String> raw = extractRawTokens(q, skipTokens);
        return new QueryHints(List.copyOf(types), List.copyOf(keywords), raw, cafe);
    }

    private RegionHint resolveRegion(RecommendRequest req, String query) {
        if (req.sidoCode() != null) {
            return new RegionHint(req.sidoCode(), req.gugunCode(), false, Set.of());
        }
        List<Sido> sidos;
        try {
            sidos = regionMapper == null ? List.of() : regionMapper.selectSidos();
        } catch (RuntimeException e) {
            log.warn("추천 시도 목록 조회 실패" + ": {}", e.getClass().getSimpleName());
            return new RegionHint(null, null, false, Set.of());
        }
        if (sidos == null || sidos.isEmpty()) {
            return new RegionHint(null, null, false, Set.of());
        }
        Sido matchedSido = null;
        Set<String> matchedTokens = new HashSet<>();
        for (Sido s : sidos) {
            String full = s.getSidoName();
            if (full == null || full.length() < 2) {
                continue;
            }
            if (query.contains(full)) {
                matchedSido = s;
                matchedTokens.add(full);
                matchedTokens.add(full.substring(0, 2));
                break;
            }
        }
        if (matchedSido == null) {
            for (Map.Entry<String, String> e : SIDO_ALIAS.entrySet()) {
                if (query.contains(e.getKey())) {
                    for (Sido s : sidos) {
                        if (e.getValue().equals(s.getSidoName())) {
                            matchedSido = s;
                            matchedTokens.add(e.getKey());
                            break;
                        }
                    }
                    if (matchedSido != null) {
                        break;
                    }
                }
            }
        }
        if (matchedSido == null) {
            for (Sido s : sidos) {
                String full = s.getSidoName();
                if (full == null || full.length() < 2) {
                    continue;
                }
                String prefix = full.substring(0, 2);
                if (query.contains(prefix)) {
                    matchedSido = s;
                    matchedTokens.add(prefix);
                    break;
                }
            }
        }
        if (matchedSido == null) {
            return new RegionHint(null, null, false, Set.of());
        }

        Integer gugunCode = null;
        Set<String> joined = joinedTerms(query);
        try {
            List<Gugun> guguns = regionMapper.selectGuguns(matchedSido.getSidoCode());
            if (guguns != null) {
                for (Gugun g : guguns) {
                    String gn = g.getGugunName();
                    if (gn == null || gn.length() < 2) {
                        continue;
                    }
                    String stem = gn.length() >= 3 && (gn.endsWith("시") || gn.endsWith("군") || gn.endsWith("구"))
                            ? gn.substring(0, gn.length() - 1) : gn;
                    if (query.contains(gn) || (stem.length() >= 2 && query.contains(stem))) {
                        // 연결된 장소 이름은 한 구군으로 제한하면 다른 구군의 후보가 빠질 수 있다.
                        if (joined.contains(gn) || joined.contains(stem)) {
                            return new RegionHint(matchedSido.getSidoCode(), null, true, matchedTokens,
                                    joined.stream().limit(5).toList());
                        }
                        gugunCode = g.getGugunCode();
                        matchedTokens.add(gn);
                        matchedTokens.add(stem);
                        break;
                    }
                }
            }
        } catch (RuntimeException e) {
            log.warn("추천 구군 목록 조회 실패" + ": {}", e.getClass().getSimpleName());
        }
        return new RegionHint(matchedSido.getSidoCode(), gugunCode, true, matchedTokens);
    }

    private static Set<String> joinedTerms(String query) {
        Set<String> terms = new LinkedHashSet<>();
        var matcher = JOINED_TERMS.matcher(query);
        while (matcher.find()) {
            for (String term : matcher.group().split("·")) {
                terms.add(term.strip().replaceFirst("(?<=[가-힣]{2})(에서|으로)$", ""));
            }
        }
        return terms;
    }

    private List<Attraction> collectCandidates(RecommendRequest req, RegionHint region, QueryHints hints,
            Double nearLat, Double nearLng, int requestedLimit) {
        Set<Integer> excluded = new HashSet<>();
        if (req.excludeNos() != null) {
            for (Integer n : req.excludeNos()) {
                if (n != null && n > 0) {
                    excluded.add(n);
                }
            }
        }
        Bounds bounds = !region.fromQuery() && req.bounds() != null && req.bounds().isValid() ? req.bounds() : null;
        int seed = Objects.hash(LocalDate.now(clock), region.sidoCode(), region.gugunCode(), hints.contentTypeIds());

        Map<Integer, Attraction> pool = new LinkedHashMap<>();
        // 일반 분위기 키워드가 후보 한도를 채우기 전에 각각의 요청 지역에서 후보를 확보한다.
        for (String area : region.areaTerms()) {
            append(pool, attractionMapper.selectRecommendCandidates(region.sidoCode(), null, null, null, null, null,
                    hints.contentTypeIds(), escapeAll(List.of(area)), currentExcludes(excluded, pool),
                    nearLat, nearLng, seed, requestedLimit), excluded);
        }
        fillFromDb(pool, region.sidoCode(), region.gugunCode(), bounds, hints, excluded, nearLat, nearLng, seed,
                requestedLimit);

        // 활성 블록 시도와 지도 범위가 어긋나 후보가 너무 적으면 지도 범위만 풀어 시도 안에서 다시 찾는다
        if (pool.size() < requestedLimit && region.sidoCode() != null && bounds != null) {
            fillFromDb(pool, region.sidoCode(), region.gugunCode(), null, hints, excluded, nearLat, nearLng, seed,
                    requestedLimit);
        }

        List<Attraction> list = new ArrayList<>(pool.values());
        list.sort(Comparator
                .comparingDouble((Attraction a) -> score(a, hints, nearLat, nearLng)).reversed()
                .thenComparingInt(a -> Objects.hash(seed, a.getNo())));
        return list.size() > MAX_CANDIDATES ? list.subList(0, MAX_CANDIDATES) : list;
    }

    private void fillFromDb(Map<Integer, Attraction> pool, Integer sidoCode, Integer gugunCode, Bounds bounds,
            QueryHints hints, Set<Integer> excluded, Double nearLat, Double nearLng, int seed, int requestedLimit) {
        Double minLat = bounds == null ? null : bounds.minLat();
        Double maxLat = bounds == null ? null : bounds.maxLat();
        Double minLng = bounds == null ? null : bounds.minLng();
        Double maxLng = bounds == null ? null : bounds.maxLng();

        // 1단계 : 카페 요청이면 카페 키워드로 음식점 안의 카페부터 모은다
        if (hints.cafe()) {
            append(pool, attractionMapper.selectRecommendCandidates(sidoCode, gugunCode, minLat, maxLat, minLng, maxLng,
                    List.of(39), escapeAll(CAFE_KEYWORDS), currentExcludes(excluded, pool), nearLat, nearLng, seed,
                    MAX_CANDIDATES - pool.size()), excluded);
        } else {
            List<String> sqlKeywords = mergeSqlKeywords(hints);
            if (!sqlKeywords.isEmpty()) {
                append(pool, attractionMapper.selectRecommendCandidates(sidoCode, gugunCode, minLat, maxLat, minLng,
                        maxLng, hints.contentTypeIds(), escapeAll(sqlKeywords), currentExcludes(excluded, pool),
                        nearLat, nearLng, seed, MAX_CANDIDATES - pool.size()), excluded);
            }
        }

        // 2단계 : 유형 힌트가 있고 아직 120곳 미만이면 해당 유형으로 보충한다
        if (pool.size() < MAX_CANDIDATES && !hints.contentTypeIds().isEmpty()) {
            append(pool, attractionMapper.selectRecommendCandidates(sidoCode, gugunCode, minLat, maxLat, minLng, maxLng,
                    hints.contentTypeIds(), List.of(), currentExcludes(excluded, pool), nearLat, nearLng, seed,
                    MAX_CANDIDATES - pool.size()), excluded);
        }

        // 3단계 : 지역·범위 내 후보가 요청 개수보다도 적으면 유형 제한 없이 보충한다
        int minDesired = Math.min(MAX_CANDIDATES, Math.max(requestedLimit * 2, 12));
        if (pool.size() < minDesired && (hints.contentTypeIds().isEmpty() || pool.size() < requestedLimit)) {
            append(pool, attractionMapper.selectRecommendCandidates(sidoCode, gugunCode, minLat, maxLat, minLng, maxLng,
                    List.of(), List.of(), currentExcludes(excluded, pool), nearLat, nearLng, seed,
                    MAX_CANDIDATES - pool.size()), excluded);
        }
    }

    private static void append(Map<Integer, Attraction> pool, List<Attraction> rows, Set<Integer> excluded) {
        if (rows == null) {
            return;
        }
        for (Attraction a : rows) {
            if (pool.size() >= MAX_CANDIDATES) {
                break;
            }
            if (a == null || excluded.contains(a.getNo())) {
                continue;
            }
            pool.putIfAbsent(a.getNo(), a);
        }
    }

    private static List<Integer> currentExcludes(Set<Integer> excluded, Map<Integer, Attraction> pool) {
        if (excluded.isEmpty() && pool.isEmpty()) {
            return List.of();
        }
        List<Integer> out = new ArrayList<>(excluded.size() + pool.size());
        out.addAll(excluded);
        out.addAll(pool.keySet());
        return out;
    }

    /** 규칙 점수 : 카페·유형·제목/개요 키워드·이미지·인기·가까운 순 가산 */
    static double score(Attraction a, QueryHints hints, Double nearLat, Double nearLng) {
        double s = 0;
        String title = lower(a.getTitle());
        String overview = lower(a.getOverview());

        if (hints.cafe()) {
            if (containsAny(title, "카페", "커피", "베이커리", "디저트", "찻집", "cafe", "coffee")) {
                s += 45;
            } else if (containsAny(overview, "카페", "커피", "베이커리", "디저트", "찻집", "cafe", "coffee")) {
                s += 18;
            }
        }
        if (a.getContentTypeId() != null && hints.contentTypeIds().contains(a.getContentTypeId())) {
            s += 25;
        }
        for (String kw : hints.keywords()) {
            String k = kw.toLowerCase(Locale.ROOT);
            if (title.contains(k)) {
                s += 20;
            } else if (overview.contains(k)) {
                s += 8;
            }
        }
        for (String kw : hints.rawKeywords()) {
            String k = kw.toLowerCase(Locale.ROOT);
            if (hints.keywords().contains(kw)) {
                continue;
            }
            if (title.contains(k)) {
                s += 16;
            } else if (overview.contains(k)) {
                s += 6;
            }
        }
        if (a.getFirstImage1() != null && !a.getFirstImage1().isBlank()) {
            s += 5;
        }
        if (a.getPopularity() != null && a.getPopularity() > 0) {
            s += Math.min(10, a.getPopularity() * 2.0);
        }
        if (nearLat != null && nearLng != null && a.getLatitude() != null && a.getLongitude() != null) {
            double km = GeoUtil.km(nearLat, nearLng, a.getLatitude(), a.getLongitude());
            if (km <= 3.0) {
                s += 36.0;
            } else if (km <= 6.0) {
                s += 24.0;
            } else if (km <= 10.0) {
                s += 12.0;
            } else {
                // 현재 Day 일정에서 10km 이상 떨어진 곳은 크게 감점해 근처 장소가 먼저 오게 한다
                s -= Math.min(40.0, (km - 10.0) * 2.5);
            }
        }
        return s;
    }

    private RecommendResponse pickWithAi(RecommendRequest req, String query, List<Attraction> candidates,
            List<Attraction> ruleCandidates, int limit, Double nearLat, Double nearLng) {
        List<Attraction> sent = candidates.size() > MAX_AI_CANDIDATES
                ? candidates.subList(0, MAX_AI_CANDIDATES) : candidates;
        Map<Integer, Attraction> byNo = new HashMap<>();
        StringBuilder lines = new StringBuilder();
        for (Attraction a : sent) {
            byNo.put(a.getNo(), a);
            lines.append(a.getNo()).append('|')
                    .append(safeCell(a.getTitle())).append('|')
                    .append(safeCell(typeLabel(a))).append('|')
                    .append(safeCell(gugunOrSido(a))).append('|')
                    .append(safeCell(shortOverview(a.getOverview()))).append('\n');
        }
        String page = req.page() == null || req.page().isBlank() ? "attractions" : req.page().trim();
        String context = trimContext(req.contextNote());

        CompletableFuture<AiOut> future = CompletableFuture.supplyAsync(() -> chatClient.prompt()
                .user(u -> u.text(prompts.placeRecommender())
                        .param("page", page)
                        .param("query", query)
                        .param("context", context.isEmpty() ? "없음" : context)
                        .param("limit", String.valueOf(limit))
                        .param("candidates", lines.toString()))
                .call().entity(AiOut.class), executor);

        AiOut out;
        try {
            out = future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            log.warn("화면 속 AI 추천 시간 초과({}ms) → 규칙 대체", timeout.toMillis());
            return ruleFallback(ruleCandidates, limit, nearLat, nearLng);
        } catch (InterruptedException e) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            log.warn("화면 속 AI 추천 중단 → 규칙 대체");
            return ruleFallback(ruleCandidates, limit, nearLat, nearLng);
        } catch (ExecutionException | RuntimeException e) {
            log.warn("화면 속 AI 추천 실패 → 규칙 대체" + ": {}", e.getClass().getSimpleName());
            return ruleFallback(ruleCandidates, limit, nearLat, nearLng);
        }

        RecommendResponse notice = noticeFor(out);
        if (notice != null) {
            return notice;
        }
        if (out == null || out.items() == null || out.items().isEmpty()) {
            return ruleFallback(ruleCandidates, limit, nearLat, nearLng);
        }

        List<Pick> picks = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        for (AiPick p : out.items()) {
            if (p == null || picks.size() >= limit) {
                continue;
            }
            Attraction a = byNo.get(p.attractionNo());
            if (a == null || !seen.add(a.getNo())) {
                continue;
            }
            String reason = p.reason() == null || p.reason().isBlank() || !KoreanText.isKorean(p.reason()) ? factReason(a, nearLat, nearLng) : p.reason().trim();
            picks.add(toPick(a, reason));
        }

        if (picks.isEmpty()) {
            return ruleFallback(ruleCandidates, limit, nearLat, nearLng);
        }
        String msg = out.message() == null || out.message().isBlank()
                ? "질문에 잘 맞는 " + picks.size() + "곳을 골라 봤어요 ✨"
                : out.message().trim();
        return new RecommendResponse(msg, picks, true, Kind.PLACE);
    }

    /** 모델이 장소를 찾는 질문이 아니라고 봤으면 그에 맞는 안내, 아니면 null */
    private static RecommendResponse noticeFor(AiOut out) {
        String kind = out == null || out.kind() == null ? "" : out.kind().trim().toUpperCase(Locale.ROOT);
        return switch (kind) {
            case "OFF_TOPIC" -> RecommendResponse.notice(Kind.OFF_TOPIC, TravelScope.OFF_TOPIC_MESSAGE, true);
            case "HELP" -> RecommendResponse.notice(Kind.HELP, HELP_MESSAGE, true);
            case "TALK" -> RecommendResponse.notice(Kind.TALK,
                    out.message() == null || out.message().isBlank() ? TALK_MESSAGE : out.message().trim(), true);
            default -> null;
        };
    }

    private static RecommendResponse ruleFallback(List<Attraction> candidates, int limit, Double nearLat, Double nearLng) {
        if (candidates.isEmpty()) {
            return RecommendResponse.notice(Kind.UNCLEAR, UNCLEAR_MESSAGE, false);
        }
        List<Pick> picks = candidates.stream().limit(limit).map(a -> toPick(a, factReason(a, nearLat, nearLng))).toList();
        return new RecommendResponse(FALLBACK_MESSAGE, picks, false, Kind.PLACE);
    }

    private static Pick toPick(Attraction a, String reason) {
        return new Pick(
                a.getNo(),
                a.getTitle() == null ? "" : a.getTitle(),
                typeLabel(a),
                reason,
                a.getFirstImage1(),
                a.getLatitude(),
                a.getLongitude(),
                a.getAddr1(),
                a.getContentTypeId(),
                a.getAreaCode(),
                a.getSiGunGuCode(),
                a.getSidoName(),
                a.getGugunName());
    }

    static String factReason(Attraction a) {
        return factReason(a, null, null);
    }

    static String factReason(Attraction a, Double nearLat, Double nearLng) {
        // 현재 일정 좌표가 있으면 주소 줄과 겹치는 "유형 · 구군" 대신 일정과의 거리·소개를 안내한다
        if (nearLat != null && nearLng != null && a.getLatitude() != null && a.getLongitude() != null) {
            double km = GeoUtil.km(nearLat, nearLng, a.getLatitude(), a.getLongitude());
            String distText = km < 1.0
                    ? String.format(Locale.ROOT, "일정 근처 약 %dm", Math.max(50, (int) Math.round(km * 1000 / 50.0) * 50))
                    : String.format(Locale.ROOT, "일정에서 약 %.1fkm", km);
            String snippet = cleanOverviewSnippet(a.getOverview());
            return snippet != null ? distText + " · " + snippet : distText;
        }
        String type = typeLabel(a);
        String region = gugunOrSido(a);
        if (region.isEmpty() || "-".equals(region)) {
            return type;
        }
        return type + " · " + region;
    }

    private static String cleanOverviewSnippet(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String cleaned = raw.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").strip();
        if (cleaned.isEmpty()) {
            return null;
        }
        int dot = cleaned.indexOf('.');
        String first = dot > 12 && dot <= 60 ? cleaned.substring(0, dot + 1) : cleaned;
        return first.length() > 54 ? first.substring(0, 52).strip() + "…" : first;
    }

    static String typeLabel(Attraction a) {
        if (a.getContentTypeName() != null && !a.getContentTypeName().isBlank()) {
            return a.getContentTypeName();
        }
        int id = a.getContentTypeId() == null ? 0 : a.getContentTypeId();
        return switch (id) {
            case 12 -> "관광지";
            case 14 -> "문화시설";
            case 15 -> "축제공연행사";
            case 25 -> "여행코스";
            case 28 -> "레포츠";
            case 32 -> "숙박";
            case 38 -> "쇼핑";
            case 39 -> "음식점";
            default -> "장소";
        };
    }

    private static String gugunOrSido(Attraction a) {
        if (a.getGugunName() != null && !a.getGugunName().isBlank()) {
            return a.getGugunName();
        }
        if (a.getSidoName() != null && !a.getSidoName().isBlank()) {
            return a.getSidoName();
        }
        return "-";
    }

    static String shortOverview(String overview) {
        if (overview == null || overview.isBlank()) {
            return "-";
        }
        String plain = WHITESPACE.matcher(HTML_TAG.matcher(overview).replaceAll(" ")).replaceAll(" ").trim();
        if (plain.isEmpty()) {
            return "-";
        }
        if (plain.codePointCount(0, plain.length()) <= MAX_OVERVIEW_CHARS) {
            return plain;
        }
        return plain.substring(0, plain.offsetByCodePoints(0, MAX_OVERVIEW_CHARS)).stripTrailing() + "…";
    }

    private static String trimContext(String note) {
        if (note == null || note.isBlank()) {
            return "";
        }
        String s = note.trim();
        return s.length() > MAX_CONTEXT_CHARS ? s.substring(0, MAX_CONTEXT_CHARS) : s;
    }

    private static int clampLimit(Integer limit) {
        if (limit == null || limit < 1) {
            return DEFAULT_LIMIT;
        }
        return Math.min(limit, MAX_LIMIT);
    }

    private static boolean validNear(Double lat, Double lng) {
        return lat != null && lng != null && lat >= 32 && lat <= 39.5 && lng >= 124 && lng <= 132;
    }

    private static List<String> mergeSqlKeywords(QueryHints hints) {
        Set<String> merged = new LinkedHashSet<>(hints.keywords());
        merged.addAll(hints.rawKeywords());
        return merged.stream().limit(8).toList();
    }

    private static List<String> extractRawTokens(String query, Set<String> skipTokens) {
        Set<String> tokens = new LinkedHashSet<>();
        for (String part : TOKEN_SPLIT.split(query)) {
            if (part.length() < 2) {
                continue;
            }
            if (STOP_WORDS.contains(part) || skipTokens.contains(part)) {
                continue;
            }
            tokens.add(part);
        }
        return List.copyOf(tokens);
    }

    private static List<String> escapeAll(List<String> keywords) {
        return keywords.stream()
                .filter(k -> k != null && !k.isBlank())
                .map(k -> k.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"))
                .toList();
    }

    private static String safeCell(String s) {
        if (s == null || s.isBlank()) {
            return "-";
        }
        return WHITESPACE.matcher(s.replace('|', '/')).replaceAll(" ").trim();
    }

    private static String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }

    private static boolean containsAny(String text, String... words) {
        for (String w : words) {
            if (text.contains(w)) {
                return true;
            }
        }
        return false;
    }
}
