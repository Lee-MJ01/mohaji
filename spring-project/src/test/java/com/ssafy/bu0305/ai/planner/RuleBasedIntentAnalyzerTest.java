package com.ssafy.bu0305.ai.planner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ssafy.bu0305.model.dto.Sido;
import com.ssafy.bu0305.model.service.RegionService;

/** 대표 시나리오 문장(S1·S3·S4·S5·S7) → 기대 의도 */
@ExtendWith(MockitoExtension.class)
class RuleBasedIntentAnalyzerTest {

    @Mock
    RegionService regionService;

    RuleBasedIntentAnalyzer analyzer;

    private static Sido sido(int code, String name) {
        Sido s = new Sido();
        s.setSidoCode(code);
        s.setSidoName(name);
        return s;
    }

    @BeforeEach
    void setUp() {
        when(regionService.getSidos()).thenReturn(List.of(sido(1, "서울"), sido(6, "부산"), sido(32, "강원특별자치도"),
                sido(39, "제주도"), sido(31, "경기도")));
        analyzer = new RuleBasedIntentAnalyzer(regionService);
    }

    @Test
    void S1_제주_숙박_추천() {
        TravelIntent i = analyzer.analyze("제주 숙박 추천해줘");

        assertThat(i.region()).isEqualTo("제주도");
        assertThat(i.contentType()).isEqualTo("숙박");
        assertThat(i.keyword()).isNull();
        assertThat(i.wantAttractions()).isTrue();
        assertThat(i.wantWeather()).isFalse();
    }

    @Test
    void S3_부산_해운대_근처_날씨_충전소() {
        TravelIntent i = analyzer.analyze("부산 해운대 근처 관광지랑 이번 주 날씨, 전기차 충전소 알려줘");

        assertThat(i.region()).isEqualTo("부산");
        assertThat(i.keyword()).isEqualTo("해운대");
        assertThat(i.wantAttractions()).isTrue();
        assertThat(i.wantNearby()).isTrue();
        assertThat(i.wantWeather()).isTrue();
        assertThat(i.wantChargers()).isTrue();
        assertThat(i.wantNews()).isFalse();
    }

    @Test
    void S4_내_관심_지역_날씨() {
        TravelIntent i = analyzer.analyze("내 관심 지역에서 갈 만한 곳이랑 날씨 알려줘");

        assertThat(i.useMyRegion()).isTrue();
        assertThat(i.region()).isNull();
        assertThat(i.wantAttractions()).isTrue();
        assertThat(i.wantWeather()).isTrue();
    }

    @Test
    void S5_강릉_소식과_관광지() {
        TravelIntent i = analyzer.analyze("강릉 여행 소식이랑 추천 관광지");

        assertThat(i.keyword()).isEqualTo("강릉");
        assertThat(i.wantNews()).isTrue();
        assertThat(i.wantAttractions()).isTrue();
    }

    @Test
    void S7_관련_없는_질문은_모두_false() {
        TravelIntent i = analyzer.analyze("EnjoyTrip 대표 전화번호는?");

        assertThat(i.region()).isNull();
        assertThat(i.keyword()).isNull();
        assertThat(i.wantAttractions()).isFalse();
        assertThat(i.wantWeather()).isFalse();
        assertThat(i.wantChargers()).isFalse();
        assertThat(i.wantNews()).isFalse();
        assertThat(i.wantNearby()).isFalse();
        assertThat(i.wantMyPlans()).isFalse();
        assertThat(i.useMyRegion()).isFalse();
    }

    @Test
    void 내_여행_계획은_wantMyPlans() {
        assertThat(analyzer.analyze("내 여행 계획 보여줘").wantMyPlans()).isTrue();
    }
}
