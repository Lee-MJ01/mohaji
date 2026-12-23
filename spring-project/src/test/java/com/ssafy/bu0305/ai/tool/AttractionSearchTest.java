package com.ssafy.bu0305.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.bu0305.ai.resource.ToolTrace;
import com.ssafy.bu0305.ai.resource.dto.AttractionInfo;
import com.ssafy.bu0305.ai.resource.dto.PlaceCheck;
import com.ssafy.bu0305.ai.tool.RegionFinder.Area;
import com.ssafy.bu0305.model.service.RegionService;

/** 로컬 DB 필요 : AI 장소 검색이 시군구·줄임말·설명을 제대로 쓰는지 */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
class AttractionSearchTest {

    @Autowired
    AttractionTool tool;
    @Autowired
    RegionService regions;
    @Autowired
    JdbcTemplate jdbc;

    private List<AttractionInfo> search(String region, String keyword, String type) {
        ToolTrace trace = new ToolTrace();
        List<AttractionInfo> found = tool.searchAttractions(region, keyword, type,
                new ToolContext(Map.of(AiToolSupport.TRACE, trace)));
        assertThat(trace.records().getFirst().success()).isTrue();
        return found;
    }

    @ParameterizedTest
    @CsvSource({ "여수, 전라남도, 여수시", "전남 여수시, 전라남도, 여수시", "경북 경주, 경상북도, 경주시", "강원도 강릉시, 강원특별자치도, 강릉시",
            "전라북도 전주, 전북특별자치도, 전주시", "제주시, 제주도, 제주시", "부산 해운대, 부산, 해운대구", "강원 고성, 강원특별자치도, 고성군",
            "부산 중구, 부산, 중구", "단양군 , 충청북도, 단양군" })
    void 시군구까지_찾는다(String text, String sido, String gugun) {
        Area area = RegionFinder.find(text, regions);

        assertThat(regions.getSidos()).filteredOn(s -> s.getSidoCode() == area.sidoCode())
                .extracting(s -> s.getSidoName()).containsExactly(sido);
        assertThat(regions.getGuguns(area.sidoCode())).filteredOn(g -> area.gugunCode().equals(g.getGugunCode()))
                .extracting(g -> g.getGugunName()).containsExactly(gugun);
    }

    @Test
    void 시도만_알거나_정할_수_없는_지역() {
        assertThat(RegionFinder.find("전남", regions).gugunCode()).isNull();
        assertThat(RegionFinder.find("부산 없는구", regions)).isEqualTo(new Area(6, null));
        assertThat(RegionFinder.find("고성", regions)).isNull(); // 강원과 경남에 모두 있다
        assertThat(RegionFinder.find("경복궁", regions)).isNull();
        assertThat(RegionFinder.find(null, regions)).isNull();
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = { "전남 여수시, -, 음식점, 여수시, 음식점", "전남, 여수 맛집, -, 여수시, 음식점",
            "여수, 맛집 추천, -, 여수시, 음식점", "경주, -, 문화시설, 경주시, 문화시설", "-, 전주 숙소, -, 전주시, 숙박" })
    void 지역과_유형을_어떻게_나눠_말해도_그_지역에서_찾는다(String region, String keyword, String type, String gugun, String expected) {
        List<AttractionInfo> found = search(region, keyword, type);

        assertThat(found).isNotEmpty().allSatisfy(a -> {
            assertThat(a.gugun()).isEqualTo(gugun);
            assertThat(a.type()).isEqualTo(expected);
            assertThat(a.note()).isNull();
        });
    }

    @Test
    void 이름에_없는_낱말은_설명에서_찾고_설명을_함께_준다() {
        List<AttractionInfo> found = search("서울", "야경", "관광지");

        assertThat(found).isNotEmpty().allMatch(a -> a.sido().equals("서울"));
        assertThat(found).anySatisfy(a -> {
            assertThat(a.title()).doesNotContain("야경");
            assertThat(a.overview()).isNotBlank();
        });
        // 이름 검색으로 찾은 곳에도 설명이 붙는다
        assertThat(search("서울", "불국사", null).getFirst().overview()).contains("대모산");
    }

    @Test
    void 맞는_곳이_없으면_대신_고른_이유를_알린다() {
        List<AttractionInfo> found = search("전남 여수시", "없는낱말임", "음식점");

        assertThat(found).isNotEmpty().allSatisfy(a -> {
            assertThat(a.gugun()).isEqualTo("여수시");
            assertThat(a.note()).contains("없는낱말임", "대신 고른 곳");
        });
        assertThat(search(null, "없는낱말임", null)).isEmpty();
    }

    @Test
    void 이름이_정확한_장소가_먼저다() {
        assertThat(search("부산", "해운대해수욕장", null).getFirst().title()).contains("해운대해수욕장");
    }

    // ---------- 실제 대화에서 못 찾던 질문. 작은 자료(02_sample.sql)에 없는 장소는 건너뛴다 ----------

    private void needs(String gugunOrSido, String titleRegex) {
        needs(gugunOrSido, titleRegex, "", 1);
    }

    /** 그 지역에 이름이 맞는 곳이 min 곳은 있어야 볼 수 있는 테스트 (typeId 가 비면 모든 유형) */
    private void needs(String gugunOrSido, String titleRegex, String typeId, int min) {
        assumeTrue(jdbc.queryForObject("""
                SELECT COUNT(*) FROM attractions a JOIN sidos s ON s.sido_code = a.area_code
                LEFT JOIN guguns g ON g.sido_code = a.area_code AND g.gugun_code = a.si_gun_gu_code
                WHERE (s.sido_name LIKE ? OR g.gugun_name = ?) AND a.title REGEXP ?
                AND (? = '' OR a.content_type_id = ?)""", Integer.class,
                gugunOrSido + "%", gugunOrSido, titleRegex, typeId, typeId) >= min, "자료에 없는 장소");
    }

    private PlaceCheck check(String region, String... names) {
        ToolTrace trace = new ToolTrace();
        PlaceCheck result = tool.checkPlaces(List.of(names), region, new ToolContext(Map.of(AiToolSupport.TRACE, trace)));
        assertThat(trace.records().getFirst().success()).isTrue();
        return result;
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = { "글램핑장, 숙박", "글램핑, -", "글램핑, 관광지" })
    void 경기도_글램핑장은_유형을_잘못_골라도_찾는다(String keyword, String type) {
        needs("경기", "글램핑");

        assertThat(search("경기도", keyword, type)).hasSize(5).allSatisfy(a -> {
            assertThat(a.title()).containsAnyOf("글램핑", "카라반");
            assertThat(a.sido()).isEqualTo("경기도");
            assertThat(a.note()).isNull();
        });
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = { "카페 투어, 여행코스", "카페투어, -", "카페, 음식점" })
    void 강릉_카페_투어(String keyword, String type) {
        needs("강릉시", "카페|커피", "39", 5);

        assertThat(search("강원 강릉시", keyword, type)).hasSize(5).allSatisfy(a -> {
            assertThat(a.gugun()).isEqualTo("강릉시");
            assertThat(a.type()).isEqualTo("음식점");
            assertThat(a.note()).isNull();
        });
    }

    @Test
    void 해돋이는_같은_뜻_이름까지_전국에서_고르게_찾는다() {
        List<AttractionInfo> found = search(null, "해돋이 명소", null);

        assertThat(found).hasSizeGreaterThanOrEqualTo(5).noneMatch(a -> List.of("음식점", "숙박", "쇼핑").contains(a.type()));
        assertThat(found).extracting(AttractionInfo::sido).doesNotHaveDuplicates();
        assertThat(found.getFirst().title()).containsAnyOf("해돋이", "일출", "해맞이");
        // 조용한 겨울바다 : 군말과 계절은 버린다
        assertThat(search(null, "조용한 겨울바다", "관광지")).hasSizeGreaterThanOrEqualTo(5)
                .extracting(AttractionInfo::sido).doesNotHaveDuplicates();
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = { "제주 애월, 카페", "애월, 카페", "-, 애월 카페", "제주 제주시 애월읍, 카페" })
    void 구군이_아닌_동네는_이름과_주소로_찾는다(String region, String keyword) {
        needs("제주시", "애월.*카페");

        assertThat(search(region, keyword, null)).hasSizeGreaterThanOrEqualTo(3).allSatisfy(a -> {
            assertThat(a.title() + a.addr()).contains("애월");
            assertThat(a.type()).isEqualTo("음식점");
            assertThat(a.note()).isNull();
        });
    }

    @Test
    void 동네_안에_모자라면_그_동네가_있는_구군에서_더_찾는다() {
        needs("성동구", "카페|커피", "39", 3);

        assertThat(search("서울 성수동", "카페", "음식점")).hasSizeGreaterThanOrEqualTo(3)
                .allSatisfy(a -> assertThat(a.gugun()).isEqualTo("성동구"));
        assertThat(search("경주 황리단길", "카페", null)).isNotEmpty().allSatisfy(a -> {
            assertThat(a.gugun()).isEqualTo("경주시");
            assertThat(a.type()).isEqualTo("음식점");
        });
        assertThat(search("부산 광안리", null, null).getFirst().title()).contains("광안리해수욕장");
    }

    @Test
    void 지역만_말하면_식당을_섞지_않고_볼거리를_준다() {
        for (String region : List.of("담양", "경북 경주시", "부산")) {
            assertThat(search(region, "가볼 만한 곳", null)).isNotEmpty()
                    .noneMatch(a -> List.of("음식점", "숙박", "쇼핑").contains(a.type()));
        }
    }

    @Test
    void 분위기_낱말은_같은_뜻으로_넓혀_찾는다() {
        needs("부산", "포장마차");

        assertThat(search("부산", "비 오는 날 실내", "문화시설")).hasSize(5).allSatisfy(a -> assertThat(a.type()).isEqualTo("문화시설"));
        assertThat(search("부산", "술집", "음식점")).isNotEmpty().allSatisfy(a -> {
            assertThat(a.type()).isEqualTo("음식점");
            assertThat(a.title()).doesNotContain("횟집");
        });
        assertThat(search("부산", "놀거리", null)).hasSize(5).noneMatch(a -> List.of("음식점", "숙박", "쇼핑").contains(a.type()));
        assertThat(search("제주", "사진 잘 나오는 곳", "관광지")).hasSize(5).allSatisfy(a -> assertThat(a.note()).isNull());
        assertThat(search("경북 경주시", "야경", "관광지").getFirst()).satisfies(a -> {
            assertThat(a.gugun()).isEqualTo("경주시");
            assertThat(a.note()).isNull();
        });
    }

    @Test
    void 단체_엠티_숙소는_펜션과_수련원을_여러_시도에서() {
        List<AttractionInfo> found = search(null, "단체 엠티 숙소", "숙박");

        assertThat(found).hasSizeGreaterThanOrEqualTo(5).allSatisfy(a -> assertThat(a.type()).isEqualTo("숙박"));
        assertThat(found).extracting(AttractionInfo::sido).doesNotHaveDuplicates();
    }

    @Test
    void 양평_강아지_동반은_먼저_양평에서_찾고_모자라면_다른_시군을_알려_준다() {
        needs("양평군", "반려");

        List<AttractionInfo> found = search("경기 양평군", "강아지", null);

        assertThat(found.getFirst().title()).contains("반려동행");
        assertThat(found).filteredOn(a -> !a.gugun().equals("양평군")).isNotEmpty()
                .allSatisfy(a -> assertThat(a.note()).contains("요청한 시군구에는 없어"));
    }

    @Test
    void 축제는_날짜를_확인하라고_알린다() {
        assertThat(search("제주", "축제", null)).isNotEmpty().allSatisfy(a -> {
            assertThat(a.type()).isEqualTo("축제공연행사");
            assertThat(a.note()).contains("날짜");
        });
    }

    @Test
    void 이름이_겹치는_지역은_양쪽을_보여_주고_어느_곳인지_묻게_한다() {
        List<AttractionInfo> found = search("고성", null, null);

        assertThat(found).extracting(AttractionInfo::sido).contains("강원특별자치도", "경상남도");
        assertThat(found).allSatisfy(a -> assertThat(a.note()).contains("강원 고성군", "경남 고성군"));
        assertThat(search("강원 고성군", null, null)).allSatisfy(a -> assertThat(a.sido()).isEqualTo("강원특별자치도"));
        // 광주는 광역시로 본다
        assertThat(search("광주", null, "음식점")).isNotEmpty().allSatisfy(a -> assertThat(a.sido()).isEqualTo("광주"));
    }

    @Test
    void 이름_확인은_띄어쓰기와_앞의_지역_이름이_달라도_찾는다() {
        needs("경주시", "동궁과 월지");

        PlaceCheck night = check("경북 경주시", "동궁과월지", "월정교", "첨성대", "경주 불국사", "없는 장소 이름");

        assertThat(night.found()).extracting(AttractionInfo::title).containsExactly("경주 동궁과 월지", "월정교", "경주 첨성대",
                "경주 불국사 [유네스코 세계유산]");
        assertThat(night.found()).allSatisfy(a -> assertThat(a.note()).isNull());
        assertThat(night.notFound()).containsExactly("없는 장소 이름");
    }

    @Test
    void 해변은_해수욕장으로도_찾고_지역을_비우면_이름_앞의_지역을_쓴다() {
        needs("양양군", "낙산해수욕장");

        assertThat(check("강원", "경포해변", "낙산해변").found()).extracting(AttractionInfo::title)
                .containsExactly("강릉 경포해수욕장", "낙산해수욕장"); // 해변과 해수욕장은 같은 말
        assertThat(check(null, "남해 독일마을", "호미곶", "성산일출봉").found()).extracting(AttractionInfo::gugun)
                .containsExactly("남해군", "포항시", "서귀포시");
    }

    @Test
    void 담양_대표_장소는_앞에_지역_이름이_붙어_있어도_이름으로_확인된다() {
        needs("담양군", "소쇄원");

        assertThat(check("전남 담양군", "메타세쿼이아길", "소쇄원", "관방제림", "죽녹원").notFound()).isEmpty();
    }

    @Test
    void 이름_확인은_다른_지역의_같은_이름이나_식당을_먼저_주지_않는다() {
        needs("경주시", "불국사");

        AttractionInfo temple = check(null, "불국사").found().getFirst(); // 서울에도 불국사가 있다
        assertThat(temple.gugun()).isEqualTo("경주시");
        assertThat(temple.type()).isEqualTo("관광지");
        assertThat(check("부산", "불국사").notFound()).containsExactly("불국사");
        assertThat(check("경북 경주시", "첨성대").found()).extracting(AttractionInfo::type).containsExactly("관광지");
    }
}
