package com.ssafy.bu0305.controller.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.model.dto.Member;

/** 게시판 API 인증·인가·검증 (로컬 MySQL 필요, 테스트 후 롤백) */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@AutoConfigureMockMvc
@Transactional
class BoardRestControllerTest {

    @Autowired
    MockMvc mockMvc;

    private Member login(String id) {
        Member m = new Member();
        m.setUserId(id);
        m.setUserName(id);
        m.setRole("USER");
        return m;
    }

    @Test
    void 비로그인_글쓰기는_401() throws Exception {
        mockMvc.perform(post("/api/boards").contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"제목\",\"content\":\"내용\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 빈_제목은_400과_메시지() throws Exception {
        mockMvc.perform(post("/api/boards").sessionAttr(SessionConst.LOGIN_MEMBER, login("ssafy"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"\",\"content\":\"내용\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("제목을 입력해 주세요."));
    }

    @Test
    void 정상_등록은_201과_id() throws Exception {
        mockMvc.perform(post("/api/boards").sessionAttr(SessionConst.LOGIN_MEMBER, login("ssafy"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"테스트 글\",\"content\":\"테스트 내용\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber());
    }

    @Test
    void 타인의_글을_PUT하면_403() throws Exception {
        // 샘플 데이터 1번 글 작성자는 traveler1
        mockMvc.perform(put("/api/boards/1").sessionAttr(SessionConst.LOGIN_MEMBER, login("seaview"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"가로채기\",\"content\":\"내용\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void 목록은_비로그인도_조회된다() throws Exception {
        mockMvc.perform(get("/api/boards?page=1&size=5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.totalPages").isNumber());
    }

    // ---------- 장소 후기 (장소 태그 + 별점) ----------

    private static final int GAMCHEON = 58727;

    private int writeReview(String userId, String body) throws Exception {
        String json = mockMvc.perform(post("/api/boards").sessionAttr(SessionConst.LOGIN_MEMBER, login(userId))
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Integer.parseInt(json.replaceAll("[^0-9]", ""));
    }

    @Test
    void 장소를_태그한_글은_상세에_장소와_별점이_나오고_장소_후기에_집계된다() throws Exception {
        int id = writeReview("ssafy", "{\"title\":\"감천 후기\",\"content\":\"골목이 예뻤어요\",\"attractionNos\":[" + GAMCHEON + "],\"rating\":5}");
        writeReview("seaview", "{\"title\":\"감천 두 번째\",\"content\":\"또 가고 싶어요\",\"attractionNos\":[" + GAMCHEON + "],\"rating\":4}");
        writeReview("seaview", "{\"title\":\"감천 별점 없음\",\"content\":\"별점은 안 남겨요\",\"attractionNos\":[" + GAMCHEON + "]}");

        mockMvc.perform(get("/api/boards/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rating").value(5))
                .andExpect(jsonPath("$.places[0].no").value(GAMCHEON))
                .andExpect(jsonPath("$.places[0].title").value("부산 감천문화마을"));

        mockMvc.perform(get("/api/attractions/" + GAMCHEON + "/reviews?page=1&size=2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(org.hamcrest.Matchers.greaterThanOrEqualTo(3)))
                .andExpect(jsonPath("$.avgRating").isNumber())
                .andExpect(jsonPath("$.distribution.5").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].excerpt").isString());

        mockMvc.perform(get("/api/attractions/review-summary?nos=" + GAMCHEON + ",1,abc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$." + GAMCHEON + ".count").value(org.hamcrest.Matchers.greaterThanOrEqualTo(3)))
                .andExpect(jsonPath("$." + GAMCHEON + ".avg").isNumber());

        mockMvc.perform(get("/api/boards?attractionNo=" + GAMCHEON + "&size=50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(3)))
                .andExpect(jsonPath("$.items[0].placeCount").value(1));
    }

    @Test
    void 장소_태그_6곳은_400_없는_장소도_400() throws Exception {
        mockMvc.perform(post("/api/boards").sessionAttr(SessionConst.LOGIN_MEMBER, login("ssafy"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"t\",\"content\":\"c\",\"attractionNos\":[1,2,3,4,5,6]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("장소는 5곳까지 태그할 수 있어요."));
        mockMvc.perform(post("/api/boards").sessionAttr(SessionConst.LOGIN_MEMBER, login("ssafy"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"t\",\"content\":\"c\",\"attractionNos\":[" + GAMCHEON + "],\"rating\":9}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("별점은 1~5점으로 남겨 주세요."));
        mockMvc.perform(post("/api/boards").sessionAttr(SessionConst.LOGIN_MEMBER, login("ssafy"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"t\",\"content\":\"c\",\"attractionNos\":[2147483000]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 글을_지우면_태그도_함께_사라지고_없는_장소_후기는_404() throws Exception {
        int id = writeReview("ssafy", "{\"title\":\"곧 삭제\",\"content\":\"내용\",\"attractionNos\":[" + GAMCHEON + "],\"rating\":3}");

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/boards/" + id)
                .sessionAttr(SessionConst.LOGIN_MEMBER, login("ssafy")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/attractions/2147483000/reviews")).andExpect(status().isNotFound());
    }
}
