package com.ssafy.bu0305.ai.itinerary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;
import com.ssafy.bu0305.ai.itinerary.IssueJudge.JudgedIssue;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.util.GeoUtil;

class ItineraryRoutePlannerTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 20);
    private static final RegionScope REGION = new RegionScope(6, null, "부산", RegionScope.Kind.METRO_CITY);
    private final AttractionMapper mapper = mock(AttractionMapper.class);
    private final ItineraryRoutePlanner planner = new ItineraryRoutePlanner(mapper);

    private static Candidate spot(int no, String name, int type, double lat) {
        return new Candidate(no, name, type, lat, 129.0, 1, "부산", 0);
    }

    private static Attraction restaurant(int no, String title, double lat) {
        Attraction a = new Attraction();
        a.setNo(no);
        a.setTitle(title);
        a.setLatitude(lat);
        a.setLongitude(129.0);
        a.setContentTypeId(39);
        return a;
    }

    private static ItineraryDraft.Item item(Candidate spot, String time, int stay) {
        return new ItineraryDraft.Item(1, spot.attractionNo(), spot.name(),
                ContentTypeLabel.of(spot.contentTypeId()), time, stay, "추천 장소예요", null);
    }

    private static CandidatePool pool(Candidate... spots) {
        return new CandidatePool(List.of(spots), List.of(), List.of(), Map.of(), List.of(), List.of());
    }

    private static NormalizedRequest request(String style, String... places) {
        return new NormalizedRequest(REGION, DAY, DAY, 2, null, style, List.of(), null, null, List.of(places), false);
    }

    @Test
    void yesterdayHotelAnchorsZigzagWithoutMovingStopsBetweenDays() {
        Candidate hotel = spot(10, "숙소", 32, 35.000);
        Candidate near = spot(11, "가까운 전시관", 14, 35.010);
        Candidate far = spot(12, "먼 전시관", 14, 35.050);
        Candidate middle = spot(13, "중간 공원", 12, 35.025);
        var first = new ItineraryDraft.Day(1, DAY, null, List.of(item(hotel, "20:30", 60)));
        var second = new ItineraryDraft.Day(2, DAY.plusDays(1), null, List.of(
                item(near, "09:00", 30), item(far, "10:00", 30), item(middle, "11:00", 30)));

        var routed = planner.plan(List.of(first, second), request(null), pool(hotel, near, far, middle), List.of());
        var optimized = routed.days().getLast();
        var validator = new DraftValidator();
        assertThat(routed.days().getFirst().items()).extracting(ItineraryDraft.Item::attractionNo).containsExactly(10);
        assertThat(optimized.date()).isEqualTo(second.date());
        assertThat(optimized.items()).extracting(ItineraryDraft.Item::attractionNo).containsExactly(11, 13, 12);
        assertThat(validator.dayKm(optimized, routed.pool())).isLessThan(validator.dayKm(second, routed.pool()));
        assertThat(GeoUtil.km(hotel.lat(), hotel.lng(), middle.lat(), middle.lng()))
                .isLessThan(GeoUtil.km(hotel.lat(), hotel.lng(), far.lat(), far.lng()) - 0.1);
        assertThat(optimized.items()).extracting(ItineraryDraft.Item::seq).containsExactly(1, 2, 3);
    }

    @Test
    void finalOrderPreservesLunchFixedVisitAndTheHotel() {
        Candidate start = spot(1, "출발 장소", 12, 35.000);
        Candidate far = spot(2, "먼 공원", 12, 35.070);
        Candidate near = spot(3, "가까운 공원", 12, 35.010);
        Candidate lunch = spot(4, "점심 식당", 39, 35.080);
        Candidate show = spot(5, "예약 공연", 14, 35.085);
        Candidate hotel = spot(6, "숙소", 32, 35.090);
        var fixedShow = new ItineraryDraft.Item(5, 5, show.name(), "문화시설",
                "14:30", 60, "예약", null, null, null, true);
        var day = new ItineraryDraft.Day(1, DAY, null, List.of(item(start, "09:00", 30),
                item(far, "09:50", 20), item(near, "10:30", 20), item(lunch, "12:00", 60),
                fixedShow, item(hotel, "20:30", 60)));

        var items = planner.plan(List.of(day), request(null, lunch.name()), pool(start, far, near, lunch, show, hotel),
                List.of()).days().getFirst().items();

        assertThat(items).extracting(ItineraryDraft.Item::attractionNo).containsExactly(1, 3, 2, 4, 5, 6);
        // 순서를 바꾸기 전 대중교통 도착 시각(09:30 +45 +20 +40 +20 +45). 순서를 바꿔도 식사 시각은 그대로 둔다
        assertThat(items.get(3).time()).isEqualTo("12:20");
        assertThat(items.get(4).time()).isEqualTo("14:30");
        assertThat(items.get(4).fixedTime()).isTrue();
        assertThat(items.getLast().time()).isEqualTo("15:40"); // 직선 0.56km 도보 10분
    }

    @Test
    void transitIncludesDetourAndWaitingBetweenStops() {
        Candidate beach = spot(1, "해운대해수욕장", 12, 35.0);
        Candidate park = spot(2, "해안공원", 12, 35.077);
        ItineraryDraft.Day day = new ItineraryDraft.Day(1, DAY, null,
                List.of(item(beach, "09:30", 60), item(park, "10:35", 60)));
        NormalizedRequest transit = new NormalizedRequest(REGION, DAY, DAY, 3, "친구", "보통",
                List.of(), null, null, List.of(), false, "TRANSIT");

        var routed = planner.plan(List.of(day), transit, pool(beach, park), List.of());

        assertThat(routed.days().getFirst().items()).extracting(ItineraryDraft.Item::time)
                .containsExactly("09:30", "11:20");
    }

    @Test
    void unspecifiedTransportUsesTransitEstimate() {
        Candidate beach = spot(1, "해운대해수욕장", 12, 35.0);
        Candidate park = spot(2, "해안공원", 12, 35.077);
        ItineraryDraft.Day day = new ItineraryDraft.Day(1, DAY, null,
                List.of(item(beach, "09:30", 60), item(park, "10:35", 60)));

        var routed = planner.plan(List.of(day), request(null), pool(beach, park), List.of());

        assertThat(routed.days().getFirst().items()).extracting(ItineraryDraft.Item::time)
                .containsExactly("09:30", "11:20");
    }

    @Test
    void lunchMovesAfterVisitAndTravel_andUsesClosestAvailableRestaurant() {
        Candidate beach = spot(1, "해운대해수욕장", 12, 35.0);
        Candidate farLunch = spot(2, "금정구 식당", 39, 35.2);
        Candidate path = spot(3, "해안산책로", 12, 35.002);
        when(mapper.selectNearbyRestaurants(6, null, 35.0, 129.0, .12, 20)).thenReturn(List.of(
                restaurant(4, "조금 먼 식당", 35.015), restaurant(5, "가까운 식당", 35.001),
                restaurant(6, "공사 중인 식당", 35.0001)));
        ItineraryDraft.Day day = new ItineraryDraft.Day(1, DAY, null,
                List.of(item(beach, "10:45", 120), item(farLunch, "12:00", 60), item(path, "13:00", 45)));

        var routed = planner.plan(List.of(day), request("바다"), pool(beach, farLunch, path),
                List.of(new JudgedIssue("AVOID", "공사 중인 식당", "공사 중이에요", "NEWS", 1)));

        var items = routed.days().getFirst().items();
        assertThat(items).extracting(ItineraryDraft.Item::attractionNo).containsExactly(1, 5, 3);
        assertThat(items).extracting(ItineraryDraft.Item::time).containsExactly("10:45", "12:50", "13:55");
        for (int i = 1; i < items.size(); i++) {
            var previous = items.get(i - 1);
            assertThat(LocalTime.parse(items.get(i).time()))
                    .isAfterOrEqualTo(LocalTime.parse(previous.time()).plusMinutes(previous.stayMin()));
        }
        assertThat(routed.pool().attractions()).anyMatch(c -> c.attractionNo() == 5);
        verify(mapper).selectNearbyRestaurants(6, null, 35.0, 129.0, .12, 20);
    }

    @Test
    void themeKeepsOnlyOneUnrelatedSight_andGivesRequestedPlacePriority() {
        Candidate beach = spot(1, "해운대해수욕장", 12, 35.0);
        Candidate wood = spot(2, "치유의 숲", 12, 35.002);
        Candidate museum = spot(3, "부산박물관", 14, 35.005);
        Candidate dinner = spot(4, "저녁 식당", 39, 35.005);
        ItineraryDraft.Day day = new ItineraryDraft.Day(1, DAY, null,
                List.of(item(beach, "10:00", 60), item(wood, "12:00", 60),
                        item(museum, "14:00", 30), item(dinner, "18:00", 60)));

        var routed = planner.plan(List.of(day), request("바다 위주", "부산박물관", "저녁 식당"),
                pool(beach, wood, museum, dinner), List.of());

        assertThat(routed.days().getFirst().items()).extracting(ItineraryDraft.Item::attractionNo).containsExactly(1, 3, 4);
        assertThat(routed.days().getFirst().items().getLast().time()).isEqualTo("18:00");
    }

    @Test
    void longAfternoonGap_insertsNearbyThemeSpotBeforeDinner() {
        Candidate lunch = spot(1, "점심 식당", 39, 35.000);
        Candidate afternoon = spot(2, "해운대해수욕장", 12, 35.002);
        Candidate dinner = spot(3, "저녁 식당", 39, 35.004);
        Candidate nearbySea = spot(10, "송정해변 전망대", 12, 35.003);
        Candidate unrelated = spot(11, "도심 박물관", 14, 35.0025);
        when(mapper.selectNearbyRestaurants(6, null, 35.003, 129.0, .12, 20)).thenReturn(List.of());
        when(mapper.selectNearbyRestaurants(6, null, 35.002, 129.0, .12, 20)).thenReturn(List.of());
        // 점심 12:00~13:00 → 해운대 13:05~15:35 (이후 18:00까지 145분 빈 시간)
        ItineraryDraft.Day day = new ItineraryDraft.Day(1, DAY, null,
                List.of(item(lunch, "12:00", 60), item(afternoon, "13:05", 150), item(dinner, "18:00", 60)));

        var routed = planner.plan(List.of(day), request("바다 위주"),
                pool(lunch, afternoon, dinner, nearbySea, unrelated), List.of());

        var items = routed.days().getFirst().items();
        assertThat(items).extracting(ItineraryDraft.Item::attractionNo).containsExactly(1, 2, 10, 3);
        assertThat(items.get(2).time()).isEqualTo("15:40");
        assertThat(items.get(2).reason()).contains("테마");
        assertThat(items.get(3).time()).isEqualTo("18:00");
    }

    @Test
    void longAfternoonGap_withoutNearbyCandidate_pullsDinnerEarlier() {
        Candidate lunch = spot(1, "점심 식당", 39, 35.000);
        Candidate afternoon = spot(2, "해운대해수욕장", 12, 35.002);
        Candidate dinner = spot(3, "저녁 식당", 39, 35.004);
        when(mapper.selectNearbyRestaurants(6, null, 35.002, 129.0, .12, 20)).thenReturn(List.of());
        // 점심 12:00~13:00 → 해운대 13:05~15:35, 넣을 후보가 없으면 저녁을 17:00으로 앞당긴다
        ItineraryDraft.Day day = new ItineraryDraft.Day(1, DAY, null,
                List.of(item(lunch, "12:00", 60), item(afternoon, "13:05", 150), item(dinner, "18:00", 60)));

        var routed = planner.plan(List.of(day), request("바다 위주"),
                pool(lunch, afternoon, dinner), List.of());

        var items = routed.days().getFirst().items();
        assertThat(items).extracting(ItineraryDraft.Item::attractionNo).containsExactly(1, 2, 3);
        assertThat(items.get(2).time()).isEqualTo("17:00");
    }

    @Test
    void removedSpot_isNotPickedAsAfternoonFiller_evenIfClosest() {
        Candidate lunch = spot(1, "점심 식당", 39, 35.000);
        Candidate afternoon = spot(2, "해운대해수욕장", 12, 35.002);
        Candidate dinner = spot(3, "저녁 식당", 39, 35.004);
        Candidate removed = spot(10, "송정해변 전망대", 12, 35.003);
        when(mapper.selectNearbyRestaurants(6, null, 35.002, 129.0, .12, 20)).thenReturn(List.of());
        ItineraryDraft.Day day = new ItineraryDraft.Day(1, DAY, null,
                List.of(item(lunch, "12:00", 60), item(afternoon, "13:05", 150), item(dinner, "18:00", 60)));

        var routed = planner.plan(List.of(day), request("바다 위주"), pool(lunch, afternoon, dinner, removed),
                List.of(), java.util.Set.of(10));

        assertThat(routed.days().getFirst().items()).extracting(ItineraryDraft.Item::attractionNo)
                .containsExactly(1, 2, 3);
    }

    @Test
    void emptyRemovedSet_keepsExistingBehavior() {
        Candidate lunch = spot(1, "점심 식당", 39, 35.000);
        Candidate afternoon = spot(2, "해운대해수욕장", 12, 35.002);
        Candidate dinner = spot(3, "저녁 식당", 39, 35.004);
        Candidate nearbySea = spot(10, "송정해변 전망대", 12, 35.003);
        when(mapper.selectNearbyRestaurants(6, null, 35.003, 129.0, .12, 20)).thenReturn(List.of());
        when(mapper.selectNearbyRestaurants(6, null, 35.002, 129.0, .12, 20)).thenReturn(List.of());
        ItineraryDraft.Day day = new ItineraryDraft.Day(1, DAY, null,
                List.of(item(lunch, "12:00", 60), item(afternoon, "13:05", 150), item(dinner, "18:00", 60)));

        var routed = planner.plan(List.of(day), request("바다 위주"), pool(lunch, afternoon, dinner, nearbySea),
                List.of(), java.util.Set.of());

        assertThat(routed.days().getFirst().items()).extracting(ItineraryDraft.Item::attractionNo)
                .containsExactly(1, 2, 10, 3);
    }

    @Test
    void removedNos_isBaseMinusNewResult() {
        Candidate a = spot(1, "가", 12, 35.0);
        Candidate b = spot(2, "나", 12, 35.0);
        Candidate c = spot(3, "다", 12, 35.0);
        ItineraryDraft base = new ItineraryDraft("d1", "c1", "제목", new ItineraryDraft.Region(6, null, "부산"), DAY, DAY, 2,
                List.of(), "AI", List.of(new ItineraryDraft.Day(1, DAY, null,
                        List.of(item(a, "10:00", 60), item(b, "12:00", 60), item(c, "14:00", 60)))),
                List.of(), List.of(), java.time.LocalDateTime.now(), false);
        var newDays = List.of(new ItineraryDraft.Day(1, DAY, null, List.of(item(a, "10:00", 60), item(c, "14:00", 60))));

        assertThat(ItineraryPipeline.removedNosOf(base, newDays)).containsExactly(2);
        assertThat(ItineraryPipeline.removedNosOf(null, newDays)).isEmpty();
    }

    @Test
    void dinnerReplacesDessertShop_andOvernightTripSuggestsLodging_andCapsMarkets() {
        Candidate beach = spot(1, "해운대해수욕장", 12, 35.158);
        Candidate market1 = spot(2, "국제시장", 38, 35.159);
        Candidate market2 = spot(3, "자갈치시장", 38, 35.160);
        Candidate bingsu = spot(4, "남천녹차팥빙수", 39, 35.1585);
        Candidate day2Spot = spot(5, "광안리해수욕장", 12, 35.153);
        Candidate hotel = spot(6, "해운대 오션 호텔", 32, 35.161);
        when(mapper.selectNearbyRestaurants(org.mockito.ArgumentMatchers.eq(6), org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.anyDouble(), org.mockito.ArgumentMatchers.anyDouble(),
                org.mockito.ArgumentMatchers.eq(.12), org.mockito.ArgumentMatchers.eq(20))).thenReturn(List.of(
                restaurant(7, "남천녹차팥빙수", 35.1585),
                restaurant(8, "해운대 국밥집", 35.162)));

        ItineraryDraft.Day day1 = new ItineraryDraft.Day(1, DAY, null,
                List.of(item(beach, "10:00", 90), item(market1, "12:00", 60),
                        item(market2, "14:00", 60), item(bingsu, "18:00", 60)));
        ItineraryDraft.Day day2 = new ItineraryDraft.Day(2, DAY.plusDays(1), null,
                List.of(item(day2Spot, "10:00", 90)));

        NormalizedRequest twoDays = new NormalizedRequest(REGION, DAY, DAY.plusDays(1), 2, null, "맛집",
                List.of(), null, null, List.of(), false);
        var routed = planner.plan(List.of(day1, day2), twoDays,
                pool(beach, market1, market2, bingsu, day2Spot, hotel), List.of());

        List<ItineraryDraft.Item> d1Items = routed.days().get(0).items();
        // 같은 날 전통시장은 1곳으로 완화
        assertThat(d1Items.stream().filter(i -> i.name().contains("시장")).count()).isLessThanOrEqualTo(1);
        // 저녁 18:00 팥빙수집 대신 일반 식당으로 교체
        assertThat(d1Items).extracting(ItineraryDraft.Item::name).contains("해운대 국밥집").doesNotContain("남천녹차팥빙수");
        // 1박 2일 첫날 끝에 숙소 제안 포함
        assertThat(d1Items.getLast().contentType()).isEqualTo("숙박");
        assertThat(d1Items.getLast().attractionNo()).isEqualTo(6);
        // 마지막 날(2일차)에는 숙소를 넣지 않는다
        assertThat(routed.days().get(1).items()).noneMatch(i -> "숙박".equals(i.contentType()));
    }

    @Test
    void 점심_뒤의_오후_카페는_저녁으로_밀리거나_식당으로_바뀌지_않는다() {
        Candidate a = spot(1, "해변", 12, 35.10);
        Candidate lunch = spot(2, "점심집", 39, 35.10);
        Candidate cafe = spot(3, "바다카페", 39, 35.101);
        Candidate dinner = spot(4, "저녁집", 39, 35.102);
        when(mapper.selectNearbyRestaurants(org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyDouble(), org.mockito.ArgumentMatchers.anyDouble(),
                org.mockito.ArgumentMatchers.anyDouble(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of(restaurant(9, "더 가까운 식당", 35.1009)));
        List<ItineraryDraft.Day> days = List.of(new ItineraryDraft.Day(1, DAY, null,
                List.of(item(a, "10:00", 90), item(lunch, "12:00", 60), item(cafe, "15:00", 60), item(dinner, "18:00", 60))));

        List<ItineraryDraft.Item> out = planner.plan(days, request(null), pool(a, lunch, cafe, dinner), List.of()).days()
                .getFirst().items();

        assertThat(out).extracting(ItineraryDraft.Item::attractionNo).contains(3);
        assertThat(out).filteredOn(it -> it.attractionNo() == 3).first()
                .satisfies(it -> assertThat(it.time()).isLessThan("17:00"));
        assertThat(out.getLast().time()).isGreaterThanOrEqualTo("17:00");
    }
}
