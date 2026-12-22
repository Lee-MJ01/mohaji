package com.ssafy.bu0305.model.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.MapPoint;
import com.ssafy.bu0305.model.dto.SearchCondition;

/** 로컬 DB 필요 : 관광지 검색과 일정 후보 */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@Transactional
class AttractionMapperTest {

    private static final int BUSAN = 6;

    @Autowired
    AttractionMapper attractionMapper;

    @Test
    void editorRelevancePrioritizesRegionAndTouristAttractionsWithoutFiltering() {
        SearchCondition c = new SearchCondition();
        c.setKeyword("해운대");
        c.setSort(SearchCondition.SORT_RELEVANCE);
        c.setPreferredSidoCode(BUSAN);
        c.setSize(50);
        var preferred = attractionMapper.selectList(c);
        assertThat(preferred).isNotEmpty();
        assertThat(preferred.getFirst().getAreaCode()).isEqualTo(BUSAN);
        c.setPage((attractionMapper.count(c) - 1) / c.getSize() + 1);
        assertThat(attractionMapper.selectList(c).getLast().getAreaCode()).isNotEqualTo(BUSAN);

        c.setPage(1);
        c.setPreferredSidoCode(null);
        var nationwide = attractionMapper.selectList(c);
        assertThat(nationwide.getFirst().getContentTypeId()).isEqualTo(12);
    }

    @Test
    void selectByTitleKeyword_findsGamcheonCultureVillage() {
        List<Attraction> found = attractionMapper.selectByTitleKeyword(BUSAN, "감천문화마을", 1);

        assertThat(found).hasSize(1);
        assertThat(found.get(0).getNo()).isEqualTo(58727);
        assertThat(found.get(0).getTitle()).isEqualTo("부산 감천문화마을");
    }

    /** 이름이 짧은 식당("불국사밀면")이 요청한 관광지를 밀어내지 않는다 */
    @Test
    void selectByTitleKeyword_prefersRequestedSightOverSimilarNames() {
        assertThat(firstTitle(35, "불국사")).isEqualTo("경주 불국사 [유네스코 세계유산]");
        assertThat(firstTitle(38, "오동도")).isEqualTo("한려해상국립공원 (오동도)");
        assertThat(firstTitle(31, "수원화성")).isEqualTo("수원 화성 [유네스코 세계유산]");
        assertThat(firstTitle(32, "경포대")).isEqualTo("강릉 경포대");
        // 앞말이 지역 이름이 아니면 같은 곳으로 보지 않는다 ("한화리조트 해운대")
        assertThat(firstTitle(BUSAN, "해운대")).startsWith("해운대");
    }

    @Test
    void selectByTitleKeyword_exactRestaurantName_isKept() {
        assertThat(firstTitle(35, "불국사밀면")).isEqualTo("불국사밀면");
    }

    /** 원본 좌표가 한국 밖(위도 19.69)으로 잘못된 곳 */
    @Test
    void selectByTitleKeyword_outsideKorea_isNotReturned() {
        assertThat(attractionMapper.selectByNo(57648).getLatitude()).isLessThan(33);
        assertThat(attractionMapper.selectByTitleKeyword(2, "부평 굴포누리 기후변화체험관", 1)).isEmpty();
    }

    private String firstTitle(int sidoCode, String keyword) {
        return attractionMapper.selectByTitleKeyword(sidoCode, keyword, 1).get(0).getTitle();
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

    @Test
    void selectMapPoints_returnsLightPointsInBox_andRespectsTypeFilter() {
        Attraction g = attractionMapper.selectByNo(58727);
        SearchCondition c = new SearchCondition();
        c.setMinLat(g.getLatitude() - .001);
        c.setMaxLat(g.getLatitude() + .001);
        c.setMinLng(g.getLongitude() - .001);
        c.setMaxLng(g.getLongitude() + .001);
        c.setSize(501);

        List<MapPoint> points = attractionMapper.selectMapPoints(c);
        assertThat(points).extracting(MapPoint::getNo).contains(58727);
        MapPoint p = points.stream().filter(x -> x.getNo() == 58727).findFirst().orElseThrow();
        assertThat(p.getTitle()).isEqualTo("부산 감천문화마을");
        assertThat(p.getLat()).isEqualTo(g.getLatitude());

        c.setContentTypeId(39); // 음식점만 → 관광지(12)인 감천문화마을은 빠진다
        assertThat(attractionMapper.selectMapPoints(c)).extracting(MapPoint::getNo).doesNotContain(58727);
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

    @Test
    void selectList_aiSeedSort_withoutKeywordUsesSeedOrder_whileDefaultStaysUnchanged() {
        SearchCondition plain = new SearchCondition();
        plain.setSidoCode(BUSAN);
        plain.setSize(10);
        List<Integer> defaultOrder = nos(attractionMapper.selectList(plain));

        SearchCondition ai1 = new SearchCondition();
        ai1.setSidoCode(BUSAN);
        ai1.setSize(10);
        ai1.setSort(SearchCondition.SORT_AI);
        ai1.setSeed(20261208);

        SearchCondition ai2 = new SearchCondition();
        ai2.setSidoCode(BUSAN);
        ai2.setSize(10);
        ai2.setSort(SearchCondition.SORT_AI);
        ai2.setSeed(20261208);

        SearchCondition aiOther = new SearchCondition();
        aiOther.setSidoCode(BUSAN);
        aiOther.setSize(10);
        aiOther.setSort(SearchCondition.SORT_AI);
        aiOther.setSeed(20261209);

        List<Integer> r1 = nos(attractionMapper.selectList(ai1));
        List<Integer> r2 = nos(attractionMapper.selectList(ai2));
        List<Integer> rOther = nos(attractionMapper.selectList(aiOther));

        assertThat(r1).hasSize(10).isEqualTo(r2);
        assertThat(r1).isNotEqualTo(rOther);
        assertThat(r1).isNotEqualTo(defaultOrder);
    }

    @Test
    void selectList_aiSeedSort_ignoredWhenKeywordIsPresent() {
        SearchCondition withKw = new SearchCondition();
        withKw.setSidoCode(BUSAN);
        withKw.setKeyword("해운대");
        withKw.setSort(SearchCondition.SORT_AI);
        withKw.setSeed(77);
        withKw.setSize(5);

        SearchCondition plainKw = new SearchCondition();
        plainKw.setSidoCode(BUSAN);
        plainKw.setKeyword("해운대");
        plainKw.setSize(5);

        assertThat(withKw.isAiSeedSort()).isFalse();
        assertThat(nos(attractionMapper.selectList(withKw))).isEqualTo(nos(attractionMapper.selectList(plainKw)));
    }

    private static List<Integer> nos(List<Attraction> rows) {
        return rows.stream().map(Attraction::getNo).toList();
    }
}
