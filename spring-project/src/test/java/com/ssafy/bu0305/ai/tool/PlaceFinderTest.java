package com.ssafy.bu0305.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.ssafy.bu0305.ai.tool.PlaceFinder.Found;
import com.ssafy.bu0305.ai.tool.PlaceFinder.Spot;
import com.ssafy.bu0305.config.RouteProperties;
import com.ssafy.bu0305.exception.ExternalApiException;
import com.ssafy.bu0305.external.KakaoLocalClient;
import com.ssafy.bu0305.external.KakaoLocalClient.LocalPlace;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.Sido;
import com.ssafy.bu0305.model.service.AttractionService;
import com.ssafy.bu0305.model.service.RegionService;

/** 장소 이름 → 좌표 : 도시 이름, 역·관광지 이름, 겹치는 이름, 카카오 실패 (카카오는 모의 객체) */
class PlaceFinderTest {

    private static final String FOOD = "음식점 > 한식 > 해물,생선";
    private static final String SIGHT = "여행 > 관광,명소 > 관광지";
    private static final String OFFICE = "사회,공공기관 > 행정기관 > 지방행정기관";
    private static final String TRAIN = "교통,수송 > 기차,철도 > 기차역";
    private static final String SUBWAY = "교통,수송 > 지하철,전철 > 수도권2호선";

    private final KakaoLocalClient kakao = mock(KakaoLocalClient.class);
    private final RegionService regions = mock(RegionService.class);
    private final AttractionService attractions = mock(AttractionService.class);

    private PlaceFinder finder(String key) {
        return new PlaceFinder(kakao, new RouteProperties(key), regions, attractions);
    }

    private Found find(String name) {
        return finder("k").find(name);
    }

    @BeforeEach
    void setUp() {
        List<Sido> sidos = new ArrayList<>();
        String[][] names = { { "1", "서울" }, { "2", "인천" }, { "3", "대전" }, { "4", "대구" }, { "5", "광주" }, { "6", "부산" }, { "7", "울산" },
                { "8", "세종특별자치시" }, { "31", "경기도" }, { "32", "강원특별자치도" }, { "35", "경상북도" }, { "36", "경상남도" }, { "38", "전라남도" }, { "39", "제주도" } };
        for (String[] n : names) {
            Sido s = new Sido();
            s.setSidoCode(Integer.parseInt(n[0]));
            s.setSidoName(n[1]);
            sidos.add(s);
        }
        when(regions.getSidos()).thenReturn(sidos);
        when(regions.getAllGuguns()).thenReturn(List.of(gugun(32, "강릉시"), gugun(32, "속초시"), gugun(32, "고성군"), gugun(36, "고성군"),
                gugun(36, "마산시"), gugun(31, "광주시"), gugun(1, "중구"), gugun(6, "중구"), gugun(4, "중구"), gugun(4, "서구"),
                gugun(6, "해운대구"), gugun(8, "세종특별자치시"), gugun(39, "제주시"), gugun(39, "서귀포시"), gugun(35, "경주시"), gugun(38, "여수시"),
                gugun(38, "담양군"), gugun(5, "북구")));
        when(attractions.search(any())).thenReturn(new PageResponse<>(List.of(), 0, 1, 10));
    }

    private static Gugun gugun(int sido, String name) {
        Gugun g = new Gugun();
        g.setSidoCode(sido);
        g.setGugunName(name);
        return g;
    }

    private static LocalPlace place(String name, String region1, String region2, double lat, double lng, String group, String path) {
        return new LocalPlace("1", name, region1 + " " + region2 + " 어느길 1", lat, lng, null, false, region1, region2, null, group, path);
    }

    private void kakao(String query, LocalPlace... found) {
        when(kakao.search(eq(query), isNull(), isNull(), isNull(), anyInt(), eq("k"))).thenReturn(List.of(found));
    }

    // ---------- 도시 이름 ----------

    @ParameterizedTest
    @ValueSource(strings = { "강릉", "강릉시", "강원 강릉", "강원특별자치도 강릉시", "강릉 시내" })
    void 도시_이름은_시청_기준이고_같은_이름의_식당으로_가지_않는다(String text) {
        kakao("강원 강릉시청", place("강릉시청 구내식당", "강원특별자치도", "강릉시", 37.0, 128.0, "FD6", FOOD),
                place("강릉시청", "강원특별자치도", "강릉시", 37.7519, 128.8761, "PO3", OFFICE));

        Spot s = find(text).spot();

        assertThat(s.name()).isEqualTo("강릉시청");
        assertThat(s.lat()).isEqualTo(37.7519);
        assertThat(s.label()).isEqualTo("강릉시청 (강원 강릉시)");
        assertThat(s.area()).isTrue();
        assertThat(s.note()).contains(text, "강릉시청");
    }

    @Test
    void 군과_구는_군청_구청이고_비슷한_이름의_다른_구청은_고르지_않는다() {
        kakao("강원 고성군청", place("고성군청", "경남", "고성군", 34.97, 128.32, "PO3", OFFICE),
                place("고성군청", "강원특별자치도", "고성군", 38.38, 128.47, "PO3", OFFICE));
        kakao("대구 서구청", place("대구광역시 달서구청", "대구", "달서구", 35.83, 128.53, "PO3", OFFICE),
                place("대구광역시 서구청", "대구", "서구", 35.87, 128.56, "PO3", OFFICE));

        assertThat(find("강원 고성군").spot().lat()).isEqualTo(38.38);
        assertThat(find("대구 서구").spot().name()).isEqualTo("대구광역시 서구청");
    }

    @ParameterizedTest
    @CsvSource({ "부산, 부산역, 부산", "부산광역시, 부산역, 부산", "제주, 제주국제공항, 제주특별자치도", "제주도, 제주국제공항, 제주특별자치도", "강원도, 강릉역, 강원특별자치도" })
    void 시도_이름은_대표_역이나_공항이고_그렇다고_밝힌다(String text, String hub, String region) {
        kakao(hub, place(hub, region, "어디구", 35.1, 129.0, null, TRAIN));

        Spot s = find(text).spot();

        assertThat(s.name()).isEqualTo(hub);
        assertThat(s.area()).isTrue();
        assertThat(s.note()).contains("'" + text + "' 기준 지점 : " + hub);
        assertThat(s.note().contains("넓은 지역")).isEqualTo("강원도".equals(text));
    }

    @Test
    void 제주시는_제주도와_달리_시청이다() {
        kakao("제주 제주시청", place("제주시청", "제주특별자치도", "제주시", 33.4996, 126.5312, "PO3", OFFICE));

        assertThat(find("제주시").spot().name()).isEqualTo("제주시청");
    }

    @Test
    void 지금은_없는_시_이름은_그_이름의_역으로_찾는다() {
        kakao("경남 마산역", place("마산역", "경남", "창원시 마산회원구", 35.236, 128.577, null, TRAIN));

        assertThat(find("마산").spot().name()).isEqualTo("마산역");
    }

    @Test
    void 광주와_전남이_합쳐진_주소로_와도_시청_군청_구청을_찾는다() {
        String merged = "전남광주통합특별시"; // 2026-12 카카오 실제 응답
        kakao("전남 여수시청", place("여수시청 주차장", merged, "여수시", 34.1, 127.1, "PK6", "교통,수송 > 교통시설 > 주차장"),
                place("여수시청", merged, "여수시", 34.7604, 127.6623, "PO3", OFFICE));
        kakao("전남 담양군청", place("담양군청 본관동", merged, "담양군", 35.3212, 126.9882, "PO3", OFFICE));
        kakao("광주 북구청", place(merged + " 북구청", merged, "북구", 35.174, 126.912, "PO3", OFFICE));

        assertThat(find("여수").spot().label()).isEqualTo("여수시청 (전남 여수시)");
        assertThat(find("담양").spot().name()).isEqualTo("담양군청 본관동");
        assertThat(find("광주 북구").spot().region1()).isEqualTo("광주");
    }

    @Test
    void 청사를_못_찾으면_이름이_들어간_관광지로_가지_않는다() {
        LocalPlace park = place("여수 가사리 생태공원", "전남", "여수시", 34.8, 127.6, "AT4", SIGHT);
        when(kakao.search(any(), any(), any(), any(), anyInt(), any())).thenReturn(List.of(park));

        Found f = find("여수");

        assertThat(f.spot()).isNull();
        assertThat(f.message()).contains("여수", "찾지 못했어요");
    }

    // ---------- 겹치는 이름 ----------

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = { "고성|강원 고성군,경남 고성군", "광주|광주광역시,경기 광주시", "광주시|광주광역시,경기 광주시", "중구|서울 중구,부산 중구,대구 중구" })
    void 겹치는_지역_이름은_고르지_않고_다시_부를_수_있는_후보를_준다(String text, String expected) {
        Found f = find(text);

        assertThat(f.spot()).isNull();
        assertThat(f.candidates()).containsExactly(expected.split(","));
        assertThat(f.message()).contains(text, "여러 곳");
        verifyNoInteractions(kakao);
    }

    @Test
    void 후보로_준_이름으로_다시_부르면_하나로_정해진다() {
        kakao("광주송정역", place("광주송정역", "광주", "광산구", 35.137, 126.791, null, TRAIN));
        kakao("경기 광주시청", place("광주시청", "경기", "광주시", 37.429, 127.255, "PO3", OFFICE));

        assertThat(find("광주광역시").spot().name()).isEqualTo("광주송정역");
        assertThat(find("경기 광주시").spot().name()).isEqualTo("광주시청");
    }

    @Test
    void 멀리_떨어진_같은_이름의_역은_후보로_주고_가까우면_한_곳으로_본다() {
        kakao("시청역", place("시청역 1호선", "서울", "중구", 37.5657, 126.9769, "SW8", SUBWAY),
                place("시청역 2호선", "서울", "중구", 37.5636, 126.9754, "SW8", SUBWAY),
                place("시청역 대전1호선", "대전", "서구", 36.3515, 127.3882, "SW8", SUBWAY));
        kakao("강남역", place("강남역 2호선", "서울", "강남구", 37.4980, 127.0276, "SW8", SUBWAY),
                place("강남역 신분당선", "서울", "강남구", 37.4968, 127.0282, "SW8", SUBWAY));

        assertThat(find("시청역").candidates()).containsExactly("서울 중구 시청역 1호선", "대전 서구 시청역 대전1호선");
        assertThat(find("강남역").spot().name()).isEqualTo("강남역 2호선");
    }

    // ---------- 역·관광지 이름 ----------

    @Test
    void 역과_공항은_시도로_잡지_않고_주차장보다_먼저_고른다() {
        kakao("서울역", place("서울역 공영주차장", "서울", "중구", 37.1, 126.1, "PK6", "교통,수송 > 교통시설 > 주차장"),
                place("서울역", "서울", "용산구", 37.5547, 126.9707, null, TRAIN));
        kakao("제주공항", place("제주공항 주차장", "제주특별자치도", "제주시", 33.1, 126.1, "PK6", "교통,수송 > 교통시설 > 주차장"),
                place("제주국제공항", "제주특별자치도", "제주시", 33.5071, 126.4934, null, "교통,수송 > 교통시설 > 공항"));

        assertThat(find("서울역").spot()).satisfies(s -> {
            assertThat(s.lat()).isEqualTo(37.5547);
            assertThat(s.area()).isFalse();
            assertThat(s.note()).isNull();
        });
        assertThat(find("제주공항").spot().name()).isEqualTo("제주국제공항");
    }

    @Test
    void 해운대는_구청도_같은_이름의_식당도_아닌_해수욕장이다() {
        kakao("해운대", place("해운대", "서울", "강남구", 37.5, 127.0, "FD6", FOOD),
                place("해운대구청", "부산", "해운대구", 35.163, 129.163, "PO3", OFFICE),
                place("해운대해수욕장", "부산", "해운대구", 35.1587, 129.1604, "AT4", SIGHT));

        assertThat(find("해운대").spot().name()).isEqualTo("해운대해수욕장");
    }

    @Test
    void 지역을_붙이면_그_지역의_같은_이름만_본다() {
        LocalPlace gyeongju = place("불국사", "경북", "경주시", 35.7898, 129.3320, "AT4", SIGHT);
        LocalPlace gangnam = place("불국사", "서울", "강남구", 37.4776, 127.0750, null, "문화,예술 > 종교 > 불교 > 절,사찰");
        kakao("경주 불국사", gangnam, gyeongju);
        kakao("제주 성산일출봉", place("성산일출봉", "제주특별자치도", "서귀포시", 33.4581, 126.9425, "AT4", SIGHT));

        assertThat(find("경주 불국사").spot().region2()).isEqualTo("경주시");
        assertThat(find("제주 성산일출봉").spot().region2()).isEqualTo("서귀포시"); // "제주"는 제주시가 아니라 제주도
    }

    @Test
    void 이름이_딱_맞지_않는_가게가_여럿이면_고르지_않는다() {
        kakao("테라로사", place("테라로사 커피공장 강릉본점", "강원특별자치도", "강릉시", 37.69, 128.89, "CE7", "음식점 > 카페"),
                place("테라로사 서종점", "경기", "양평군", 37.6, 127.3, "CE7", "음식점 > 카페"));

        Found f = find("테라로사");

        assertThat(f.spot()).isNull();
        assertThat(f.candidates()).isEmpty(); // 가게는 후보로 내지 않는다
        assertThat(f.message()).contains("테라로사", "여러 곳");
    }

    @Test
    void 이름이_다른_곳을_고르면_note_로_밝힌다() {
        kakao("속초 중앙시장", place("속초관광수산시장 공영주차장", "강원특별자치도", "속초시", 38.2, 128.5, "PK6", "교통,수송 > 교통시설 > 주차장 > 공영주차장"),
                place("속초관광수산시장", "강원특별자치도", "속초시", 38.2046, 128.5903, null, "가정,생활 > 시장"),
                place("속초중앙시장 생감자옹심이", "강원특별자치도", "속초시", 38.2047, 128.5905, "FD6", FOOD));

        assertThat(find("속초 중앙시장").spot().note()).contains("속초 중앙시장", "속초관광수산시장");
    }

    @Test
    void 널리_쓰는_별칭은_가게가_아니라_카카오가_먼저_준_관광지로_풀고_밝힌다() {
        kakao("남산타워", place("YTN서울타워", "서울", "용산구", 37.55127, 126.9882, null, "여행 > 관광,명소"),
                place("N서울타워", "서울", "용산구", 37.5513, 126.9882, "AT4", "여행 > 관광,명소 > 전망대"),
                place("목멱산방 남산타워점", "서울", "중구", 37.5553, 126.9853, "FD6", FOOD),
                place("남산타워공인중개사사무소", "서울", "중구", 37.5582, 126.9819, "AG2", "부동산 > 부동산서비스 > 부동산중개업"));

        Found f = find("남산타워");

        assertThat(f.spot().name()).isEqualTo("N서울타워");
        assertThat(f.spot().note()).contains("남산타워", "N서울타워");
    }

    @Test
    void 이름이_똑같은_절이_그_안의_다보탑보다_먼저다() {
        kakao("불국사", place("불국사 다보탑", "경북", "경주시", 35.78999, 129.3322, null, "여행 > 관광,명소 > 문화유적 > 탑,비석"),
                place("불국사", "경북", "경주시", 35.78991, 129.3318, null, "문화,예술 > 종교 > 불교 > 절,사찰"));

        assertThat(find("불국사").spot().name()).isEqualTo("불국사");
    }

    @Test
    void 카카오에_낱말만_맞는_곳뿐이면_이름이_같은_우리_관광지가_먼저다() {
        kakao("대관령 양떼목장", place("대관령순수양떼목장 아기동물원", "강원특별자치도", "평창군", 37.6589, 128.7197, "AT4", SIGHT));
        Attraction farm = attraction("대관령양떼목장", 12, "강원특별자치도", "평창군", 37.6876, 128.7533);
        farm.setAreaCode(32);
        when(attractions.search(any())).thenReturn(new PageResponse<>(List.of(farm), 1, 1, 10));

        assertThat(find("대관령 양떼목장").spot().name()).isEqualTo("대관령양떼목장");
    }

    @Test
    void 목장은_가게가_아니라_장소다() {
        kakao("대관령 양떼목장", place("대관령양떼목장 매표소", "강원특별자치도", "평창군", 37.6, 128.7, null, "서비스,산업 > 관리,운영 > 매표소"),
                place("대관령순수양떼목장 아기동물원", "강원특별자치도", "평창군", 37.6589, 128.7197, "AT4", SIGHT),
                place("대관령양떼목장", "강원특별자치도", "평창군", 37.6886, 128.7525, null, "서비스,산업 > 축산업 > 농장,목장"));

        assertThat(find("대관령 양떼목장").spot()).satisfies(s -> {
            assertThat(s.name()).isEqualTo("대관령양떼목장");
            assertThat(s.note()).isNull();
        });
    }

    @Test
    void 이름_일부만_맞는_곳보다_카카오가_먼저_준_장소를_고르고_어느_쪽이든_밝힌다() {
        String farm = "서비스,산업 > 축산업 > 농장,목장";
        LocalPlace other = place("괴산삼양목장 웅이네농장", "충북", "괴산군", 36.8, 127.8, null, farm);
        kakao("삼양목장", place("삼양라운드힐", "강원특별자치도", "평창군", 37.72, 128.72, null, farm), other);
        kakao("삼양 목장", other);

        assertThat(find("삼양목장").spot()).satisfies(s -> {
            assertThat(s.name()).isEqualTo("삼양라운드힐");
            assertThat(s.note()).contains("삼양목장", "삼양라운드힐");
        });
        assertThat(find("삼양 목장").spot().note()).contains("괴산삼양목장");
    }

    // ---------- 카카오 실패·없음 ----------

    private static Attraction attraction(String title, int type, String sido, String gugun, double lat, double lng) {
        Attraction a = new Attraction();
        a.setTitle(title);
        a.setContentTypeId(type);
        a.setSidoName(sido);
        a.setGugunName(gugun);
        a.setAreaCode(6);
        a.setLatitude(lat);
        a.setLongitude(lng);
        return a;
    }

    @Test
    void 카카오가_실패하면_우리_관광지에서_찾고_식당은_고르지_않는다() {
        when(kakao.search(any(), any(), any(), any(), anyInt(), any())).thenThrow(new ExternalApiException("x"));
        when(attractions.search(any())).thenReturn(new PageResponse<>(List.of(attraction("맛있는 감천문화마을", 39, "부산", "사하구", 35.2, 129.2),
                attraction("부산 감천문화마을", 12, "부산", "사하구", 35.0975, 129.0106)), 2, 1, 10));

        assertThat(find("감천문화마을").spot().label()).isEqualTo("부산 감천문화마을 (부산 사하구)");
    }

    @Test
    void 카카오가_실패하고_관광지에도_없으면_못_찾은_것과_구분해_알리고_캐시하지_않는다() {
        when(kakao.search(any(), any(), any(), any(), anyInt(), any())).thenThrow(new ExternalApiException("x"));
        PlaceFinder finder = finder("k");

        assertThat(finder.find("서울역").message()).isEqualTo(PlaceFinder.UNAVAILABLE);
        assertThat(finder.find("강릉").message()).isEqualTo(PlaceFinder.UNAVAILABLE);
        finder.find("서울역");
        verify(kakao, times(4)).search(eq("서울역"), any(), any(), any(), anyInt(), any()); // 두 번 물을 때마다 한 번씩 다시 시도
    }

    @Test
    void 없는_이름과_빈_이름() {
        assertThat(find("아무데도없는곳").message()).contains("아무데도없는곳", "찾지 못했어요");
        assertThat(find(" ").message()).contains("장소 이름");
        assertThat(find(null).message()).contains("장소 이름");
        assertThat(finder("").find("서울역").message()).isEqualTo(PlaceFinder.UNAVAILABLE); // 카카오 키 없음
    }

    @Test
    void 찾은_이름은_다시_묻지_않는다() {
        kakao("경복궁", place("경복궁", "서울", "종로구", 37.5796, 126.9770, "AT4", SIGHT));
        PlaceFinder finder = finder("k");

        finder.find("경복궁");
        finder.find("경복궁");

        verify(kakao, times(1)).search(any(), any(), any(), any(), anyInt(), any());
    }
}
