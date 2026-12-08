package com.ssafy.bu0305.model.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.SearchCondition;

/** 로컬 DB 필요 : 관광지 검색과 일정 후보 */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@Transactional
class AttractionMapperTest {

    private static final int BUSAN = 6;

    @Autowired
    AttractionMapper attractionMapper;

    @Test
    void selectByTitleKeyword_findsGamcheonCultureVillage() {
        List<Attraction> found = attractionMapper.selectByTitleKeyword(BUSAN, "감천문화마을", 1);

        assertThat(found).hasSize(1);
        assertThat(found.get(0).getNo()).isEqualTo(58727);
        assertThat(found.get(0).getTitle()).isEqualTo("부산 감천문화마을");
    }

    @Test
    void selectByTitleKeyword_ignoresSpaces() {
        List<Attraction> found = attractionMapper.selectByTitleKeyword(BUSAN, "감천 문화 마을", 1);

        assertThat(found).extracting(Attraction::getNo).containsExactly(58727);
    }

    @Test
    void selectList_nearSort_returnsClosestFirst_andPagesContinue() {
        // 감천문화마을 좌표 근처 기준 → 첫 결과는 거리 순, 2페이지는 1페이지와 겹치지 않는다
        Attraction g = attractionMapper.selectByNo(58727);
        SearchCondition c = new SearchCondition();
        c.setSidoCode(BUSAN);
        c.setNearLat(g.getLatitude());
        c.setNearLng(g.getLongitude());
        c.setSize(20);
        List<Attraction> p1 = attractionMapper.selectList(c);
        c.setPage(2);
        List<Attraction> p2 = attractionMapper.selectList(c);

        assertThat(p1).hasSize(20);
        double d0 = dist(p1.get(0), g);
        double d19 = dist(p1.get(19), g);
        assertThat(d0).isLessThanOrEqualTo(d19);
        assertThat(dist(p2.get(0), g)).isGreaterThanOrEqualTo(d19);
        assertThat(nos(p2)).doesNotContainAnyElementsOf(nos(p1));
    }

    @Test
    void boundsLimitBothListAndCount_andCombineWithSidoAndGugun() {
        Attraction g = attractionMapper.selectByNo(58727);
        SearchCondition c = aroundGamcheon(g);
        assertThat(nos(attractionMapper.selectList(c))).containsExactly(58727);
        assertThat(attractionMapper.count(c)).isEqualTo(1);

        c.setGugunCode(g.getSiGunGuCode() + 1);
        assertThat(attractionMapper.selectList(c)).isEmpty();
        assertThat(attractionMapper.count(c)).isZero();
        c.setGugunCode(null);
        c.setSidoCode(1);
        assertThat(attractionMapper.selectList(c)).isEmpty();
        assertThat(attractionMapper.count(c)).isZero();
    }

    @Test
    void eitherOversizedSpanIsIgnoredForBothListAndCount() {
        Attraction g = attractionMapper.selectByNo(58727);
        SearchCondition c = aroundGamcheon(g);
        // 위도나 경도 범위가 정상이라면 감천문화마을은 들어가지 않는다
        c.setMinLng(125.0);
        c.setMaxLng(126.0);
        assertThat(attractionMapper.count(c)).isZero();
        c.setMinLat(29.0);
        c.setMaxLat(36.0);
        assertThat(nos(attractionMapper.selectList(c))).containsExactly(58727);
        assertThat(attractionMapper.count(c)).isEqualTo(1);

        c.setMinLat(36.0);
        c.setMaxLat(37.0);
        c.setMinLng(125.0);
        c.setMaxLng(132.0);
        assertThat(nos(attractionMapper.selectList(c))).containsExactly(58727);
        assertThat(attractionMapper.count(c)).isEqualTo(1);
    }

    private static SearchCondition aroundGamcheon(Attraction g) {
        SearchCondition c = new SearchCondition();
        c.setSidoCode(BUSAN);
        c.setGugunCode(g.getSiGunGuCode());
        c.setKeyword(g.getTitle());
        c.setMinLat(g.getLatitude() - .001);
        c.setMaxLat(g.getLatitude() + .001);
        c.setMinLng(g.getLongitude() - .001);
        c.setMaxLng(g.getLongitude() + .001);
        return c;
    }

    private static double dist(Attraction a, Attraction b) {
        double dy = a.getLatitude() - b.getLatitude();
        double dx = (a.getLongitude() - b.getLongitude()) * 0.81;
        return dy * dy + dx * dx;
    }

    @Test
    void selectByTitleKeyword_unknownName_isEmpty() {
        assertThat(attractionMapper.selectByTitleKeyword(BUSAN, "없는장소이름123", 1)).isEmpty();
    }

    @Test
    void selectByTitleKeyword_otherSido_isNotReturned() {
        assertThat(attractionMapper.selectByTitleKeyword(1, "감천문화마을", 1)).isEmpty();
    }

    @Test
    void selectPopularCandidates_seedShufflesPool_sameSeedSameResult() {
        List<Integer> food = List.of(39);

        List<Integer> a1 = nos(attractionMapper.selectPopularCandidates(BUSAN, null, food, 300, 1));
        List<Integer> a2 = nos(attractionMapper.selectPopularCandidates(BUSAN, null, food, 300, 1));
        List<Integer> b = nos(attractionMapper.selectPopularCandidates(BUSAN, null, food, 300, 2));

        assertThat(a1).isEqualTo(a2);
        assertThat(a1).isNotEqualTo(b);
    }

    private static List<Integer> nos(List<Attraction> rows) {
        return rows.stream().map(Attraction::getNo).toList();
    }
}
