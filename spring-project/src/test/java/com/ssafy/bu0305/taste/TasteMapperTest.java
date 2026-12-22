package com.ssafy.bu0305.taste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.ssafy.bu0305.model.dto.Attraction;

/** 추천 후보 : 번호가 뒤쪽인 유형(음식점)이 잘려 나가지 않는다. 관광지 데이터가 든 DB 가 필요하다 */
@SpringBootTest
class TasteMapperTest {

    private static final int GYEONGGI = 31;

    @Autowired
    private TasteMapper mapper;

    @Test
    void 경기_후보에_모든_유형이_들어온다() {
        List<Attraction> found = mapper.candidates("room-a", GYEONGGI, null, 50);
        assumeTrue(!found.isEmpty(), "관광지 데이터 없음");

        Map<Integer, Long> byType = found.stream().collect(Collectors.groupingBy(Attraction::getContentTypeId, Collectors.counting()));
        assertThat(byType).containsOnlyKeys(12, 14, 28, 38, 39).allSatisfy((type, count) -> assertThat(count).isEqualTo(50));
        assertThat(mapper.candidates("room-a", GYEONGGI, null, 50)).extracting(Attraction::getNo)
                .containsExactlyElementsOf(found.stream().map(Attraction::getNo).toList());
    }

    @Test
    void 전국_후보는_시도마다_음식점과_관광지를_함께_뽑는다() {
        List<Attraction> found = mapper.candidatesNationwide("room-a", List.of(1, 6, GYEONGGI), 5);
        assumeTrue(!found.isEmpty(), "관광지 데이터 없음");

        Map<Integer, List<Integer>> types = found.stream().collect(Collectors.groupingBy(Attraction::getAreaCode,
                Collectors.mapping(Attraction::getContentTypeId, Collectors.toList())));
        assertThat(types).containsOnlyKeys(1, 6, GYEONGGI)
                .allSatisfy((sido, t) -> assertThat(t).hasSize(25).contains(12, 14, 28, 38, 39));
    }
}
