package com.ssafy.bu0305.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.ssafy.bu0305.ai.resource.ToolTrace;
import com.ssafy.bu0305.ai.resource.dto.AttractionInfo;
import com.ssafy.bu0305.ai.tool.RegionFinder.Area;
import com.ssafy.bu0305.model.service.RegionService;

/** 로컬 DB 필요 : AI 장소 검색이 시군구·줄임말·설명을 제대로 쓰는지 */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
class AttractionSearchTest {

    @Autowired
    AttractionTool tool;
    @Autowired
    RegionService regions;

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
}
