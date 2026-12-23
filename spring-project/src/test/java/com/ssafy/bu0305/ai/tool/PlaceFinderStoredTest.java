package com.ssafy.bu0305.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.bu0305.config.RouteProperties;
import com.ssafy.bu0305.external.KakaoLocalClient;
import com.ssafy.bu0305.model.service.AttractionService;
import com.ssafy.bu0305.model.service.RegionService;

/** 로컬 DB 필요 : 카카오를 쓸 수 없을 때 우리 관광지로 찾기, 실제 시군구 표에서 겹치는 이름 */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
class PlaceFinderStoredTest {

    @Autowired
    RegionService regions;
    @Autowired
    AttractionService attractions;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void needsAllAttractions() {
        assumeTrue(jdbc.queryForObject("SELECT COUNT(*) FROM attractions", Integer.class) > 40_000,
                "전체 관광지 자료가 있어야 볼 수 있는 테스트");
    }

    private PlaceFinder finder() {
        return new PlaceFinder(mock(KakaoLocalClient.class), new RouteProperties(""), regions, attractions);
    }

    @ParameterizedTest
    @CsvSource({ "감천문화마을, 부산 감천문화마을, 부산 사하구", "성산일출봉, 성산일출봉, 제주 서귀포시", "제주 성산일출봉, 성산일출봉, 제주 서귀포시",
            "경주 불국사, 경주 불국사, 경북 경주시", "대관령 양떼목장, 대관령양떼목장, 강원 평창군" })
    void 관광지_이름으로_찾는다(String text, String name, String region) {
        assertThat(finder().find(text).spot().label()).isEqualTo(name + " (" + region + ")");
    }

    @ParameterizedTest
    @ValueSource(strings = { "해운대", "부산 해운대" })
    void 이름_앞부분만_맞으면_그_동네의_관광지이고_이름이_끝에_붙은_리조트는_아니다(String text) {
        assertThat(finder().find(text).spot().label()).startsWith("해운대").endsWith("(부산 해운대구)");
    }

    @Test
    void 실제_시군구_표에서_겹치는_이름은_후보를_준다() {
        assertThat(finder().find("고성").candidates()).containsExactlyInAnyOrder("강원 고성군", "경남 고성군");
        assertThat(finder().find("광주").candidates()).containsExactlyInAnyOrder("광주광역시", "경기 광주시");
        assertThat(finder().find("중구").candidates()).hasSize(6).contains("서울 중구", "부산 중구");
        assertThat(finder().find("불국사").candidates()).contains("경북 경주시 경주 불국사", "서울 강남구 불국사");
    }
}
