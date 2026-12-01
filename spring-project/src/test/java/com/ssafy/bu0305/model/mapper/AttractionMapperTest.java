package com.ssafy.bu0305.model.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.model.dto.Attraction;

/** 로컬 DB 필요 : 일정 후보용 이름 검색 */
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
