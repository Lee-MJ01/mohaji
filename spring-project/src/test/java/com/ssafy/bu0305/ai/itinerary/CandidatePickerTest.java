package com.ssafy.bu0305.ai.itinerary;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;

class CandidatePickerTest {

    private static Candidate c(int no, int gugun, int popularity) {
        return new Candidate(no, "P" + no, 12, 35.0, 129.0, gugun, "a", popularity);
    }

    /** 구군 1·2·3 에 5곳씩, 번호는 구군*100+순번 (인기 없음) */
    private static List<Candidate> threeGuguns() {
        List<Candidate> all = new ArrayList<>();
        for (int g = 1; g <= 3; g++) {
            for (int i = 1; i <= 5; i++) {
                all.add(c(g * 100 + i, g, 0));
            }
        }
        return all;
    }

    @Test
    void popularFirst_byPopularityDesc() {
        List<Candidate> all = new ArrayList<>(threeGuguns());
        all.add(c(900, 2, 3));
        all.add(c(901, 3, 7));

        List<Candidate> out = CandidatePicker.pick(all, 5, 1L);

        assertThat(out).hasSize(5);
        assertThat(out.get(0).attractionNo()).isEqualTo(901);
        assertThat(out.get(1).attractionNo()).isEqualTo(900);
    }

    @Test
    void morePopularThanN_onlyPopularReturned() {
        List<Candidate> all = new ArrayList<>(threeGuguns());
        all.add(c(900, 2, 3));
        all.add(c(901, 3, 7));

        assertThat(CandidatePicker.pick(all, 2, 1L)).extracting(Candidate::attractionNo).containsExactly(901, 900);
    }

    @Test
    void roundRobinAcrossGuguns() {
        List<Candidate> out = CandidatePicker.pick(threeGuguns(), 6, 42L);

        assertThat(out).hasSize(6);
        // 구군을 돌아가며 하나씩 : 앞 3개는 서로 다른 구군, 구군마다 2곳씩
        assertThat(out.subList(0, 3)).extracting(Candidate::gugunCode).containsExactlyInAnyOrder(1, 2, 3);
        assertThat(out).extracting(Candidate::gugunCode).containsExactlyInAnyOrder(1, 1, 2, 2, 3, 3);
    }

    @Test
    void sameSeed_sameResult() {
        assertThat(CandidatePicker.pick(threeGuguns(), 9, 7L)).isEqualTo(CandidatePicker.pick(threeGuguns(), 9, 7L));
    }

    @Test
    void differentSeed_differentOrder() {
        List<Integer> a = CandidatePicker.pick(threeGuguns(), 9, 1L).stream().map(Candidate::attractionNo).toList();
        boolean differs = false;
        for (long seed = 2; seed < 12 && !differs; seed++) {
            differs = !a.equals(CandidatePicker.pick(threeGuguns(), 9, seed).stream().map(Candidate::attractionNo)
                    .toList());
        }
        assertThat(differs).isTrue();
    }

    @Test
    void fewerThanN_returnsAll() {
        List<Candidate> all = threeGuguns().subList(0, 4);

        assertThat(CandidatePicker.pick(all, 10, 1L)).hasSize(4).containsExactlyInAnyOrderElementsOf(all);
    }

    @Test
    void nullGugun_treatedAsOneGroup_andNoDuplicates() {
        List<Candidate> all = new ArrayList<>();
        for (int i = 1; i <= 4; i++) {
            all.add(new Candidate(i, "N" + i, 12, 35.0, 129.0, null, "a", 0));
        }
        all.add(c(10, 1, 0));

        List<Candidate> out = CandidatePicker.pick(all, 5, 3L);

        assertThat(out).extracting(Candidate::attractionNo).doesNotHaveDuplicates().hasSize(5);
    }

    @Test
    void emptyOrZero_returnsEmpty() {
        assertThat(CandidatePicker.pick(List.of(), 5, 1L)).isEmpty();
        assertThat(CandidatePicker.pick(threeGuguns(), 0, 1L)).isEmpty();
    }
}
