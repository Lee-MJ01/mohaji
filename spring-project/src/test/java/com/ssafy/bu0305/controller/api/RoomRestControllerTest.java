package com.ssafy.bu0305.controller.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.room.TripRoomMapper;

/** 여행방 REST 인증·권한·응답 (로컬 MySQL 필요, 테스트 후 롤백) */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@AutoConfigureMockMvc
@Transactional
class RoomRestControllerTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    TripRoomMapper mapper;

    @BeforeEach
    void setUp() {
        addMember("rc_owner", "방장");
        addMember("rc_a", "에이");
        addMember("rc_b", "비이");
    }

    private void addMember(String id, String name) {
        jdbc.update("INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain) VALUES (?, ?, 'x', ?, 'test.com')",
                id, name, id);
    }

    private Member login(String id) {
        Member m = new Member();
        m.setUserId(id);
        m.setUserName(id);
        m.setRole("USER");
        return m;
    }

    private String createRoom() throws Exception {
        MvcResult r = mockMvc.perform(post("/api/rooms").sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_owner"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"제주 여행\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.room.title").value("제주 여행"))
                .andExpect(jsonPath("$.me.role").value("OWNER"))
                .andExpect(jsonPath("$.inviteToken").isString())
                .andReturn();
        return JsonPath.read(r.getResponse().getContentAsString(), "$.room.roomId");
    }

    @Test
    void 비로그인은_미리보기_외_방_API가_401() throws Exception {
        mockMvc.perform(get("/api/rooms")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/rooms").contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"a\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/rooms/abc")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/rooms/join/sometoken")).andExpect(status().isUnauthorized());
    }

    @Test
    void 비로그인_초대_미리보기와_입장_거절() throws Exception {
        String roomId = createRoom();
        String token = mapper.findRoom(roomId).getInviteToken();

        mockMvc.perform(get("/api/rooms/join/" + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("제주 여행"))
                .andExpect(jsonPath("$.ownerName").value("방장"))
                .andExpect(jsonPath("$.memberCount").value(1))
                .andExpect(jsonPath("$.full").value(false))
                .andExpect(jsonPath("$.alreadyMember").value(false))
                .andExpect(jsonPath("$.roomId").doesNotExist());

        String bad = "ThisIsAWrongGuestToken_1234567890abcdefghijk";
        MvcResult badRes = mockMvc.perform(get("/api/rooms/join/" + bad))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("초대 링크가 바뀌었거나 없는 방이에요."))
                .andReturn();
        assertFalse(badRes.getResponse().getContentAsString().contains(bad));

        mockMvc.perform(post("/api/rooms/join/" + token))
                .andExpect(status().isUnauthorized());
        assertEquals(1, mapper.countMembers(roomId));
    }

    @Test
    void 빈_이름은_400과_메시지() throws Exception {
        mockMvc.perform(post("/api/rooms").sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_owner"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("방 이름은 1~40자로 써 주세요."));
    }

    @Test
    void 남의_방과_없는_방은_403_메시지가_같다() throws Exception {
        String roomId = createRoom();
        mockMvc.perform(get("/api/rooms/" + roomId).sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_a")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("들어갈 수 없는 방이에요."));
        mockMvc.perform(get("/api/rooms/00000000-0000-0000-0000-000000000000")
                .sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_a")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("들어갈 수 없는 방이에요."));
        mockMvc.perform(patch("/api/rooms/" + roomId).sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_a"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"x\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/rooms/" + roomId).sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_a")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/rooms/" + roomId + "/invite-token").sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_a")))
                .andExpect(status().isForbidden());
    }

    @Test
    void 전체_흐름_만들기_초대_입장_이름변경_넘기기_나가기() throws Exception {
        String roomId = createRoom();
        String token = mapper.findRoom(roomId).getInviteToken();

        mockMvc.perform(get("/api/rooms/join/" + token).sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_a")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("제주 여행"))
                .andExpect(jsonPath("$.ownerName").value("방장"))
                .andExpect(jsonPath("$.memberCount").value(1))
                .andExpect(jsonPath("$.full").value(false))
                .andExpect(jsonPath("$.alreadyMember").value(false))
                .andExpect(jsonPath("$.roomId").doesNotExist());

        mockMvc.perform(post("/api/rooms/join/" + token).sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_a")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roomId").value(roomId));

        mockMvc.perform(get("/api/rooms").sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_a")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].roomId").value(roomId))
                .andExpect(jsonPath("$[0].memberCount").value(2));

        mockMvc.perform(get("/api/rooms/" + roomId).sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_a")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.me.role").value("EDITOR"))
                .andExpect(jsonPath("$.members.length()").value(2))
                .andExpect(jsonPath("$.room.inviteToken").doesNotExist());

        mockMvc.perform(patch("/api/rooms/" + roomId).sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_owner"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"부산 여행\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/rooms/" + roomId + "/owner").sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_owner"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":\"rc_a\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/rooms/" + roomId + "/members/rc_owner")
                .sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_owner")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/rooms/" + roomId).sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_owner")))
                .andExpect(status().isForbidden());
    }

    @Test
    void 방장이_다른_멤버를_내보내고_방장은_자신을_내보낼수_없다() throws Exception {
        String roomId = createRoom();
        String token = mapper.findRoom(roomId).getInviteToken();
        mockMvc.perform(post("/api/rooms/join/" + token).sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_a")))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/rooms/" + roomId + "/members/rc_a")
                .sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_b")))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/rooms/" + roomId + "/members/rc_owner")
                .sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_owner")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("방장은 방장을 넘긴 뒤 나갈 수 있어요."));
        mockMvc.perform(delete("/api/rooms/" + roomId + "/members/rc_a")
                .sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_owner")))
                .andExpect(status().isOk());
    }

    @Test
    void 초대_토큰이_틀려도_오류_메시지에_토큰이_없다() throws Exception {
        String bad = "ThisIsAWrongTokenValue_1234567890abcdefghijk";
        MvcResult r = mockMvc.perform(post("/api/rooms/join/" + bad).sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_a")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("초대 링크가 바뀌었거나 없는 방이에요."))
                .andReturn();
        assertFalse(r.getResponse().getContentAsString().contains(bad));
        MvcResult p = mockMvc.perform(get("/api/rooms/join/" + bad).sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_a")))
                .andExpect(status().isForbidden()).andReturn();
        assertFalse(p.getResponse().getContentAsString().contains(bad));
    }

    @Test
    void 링크_새로_만들면_응답에_새_토큰이_있고_예전_링크는_거절() throws Exception {
        String roomId = createRoom();
        String old = mapper.findRoom(roomId).getInviteToken();
        mockMvc.perform(post("/api/rooms/" + roomId + "/invite-token").sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_owner")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inviteToken").isString());
        mockMvc.perform(post("/api/rooms/join/" + old).sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_a")))
                .andExpect(status().isForbidden());
    }

    // ---------- 대화·날짜·예산·찜·할 일 ----------

    private MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder b, String userId) {
        return b.sessionAttr(SessionConst.LOGIN_MEMBER, login(userId)).contentType(MediaType.APPLICATION_JSON);
    }

    @Test
    void 대화_501자는_400_500자는_201() throws Exception {
        String roomId = createRoom();
        mockMvc.perform(as(post("/api/rooms/" + roomId + "/messages"), "rc_owner")
                .content("{\"content\":\"" + "가".repeat(501) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("대화는 1~500자로 써 주세요."));
        mockMvc.perform(as(post("/api/rooms/" + roomId + "/messages"), "rc_owner")
                .content("{\"content\":\"" + "가".repeat(500) + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("USER"))
                .andExpect(jsonPath("$.userName").value("방장"));
        mockMvc.perform(as(get("/api/rooms/" + roomId + "/messages"), "rc_owner"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages").isArray())
                .andExpect(jsonPath("$.hasMore").value(false));
    }

    @Test
    void 방_안의_기능은_멤버가_아니면_모두_같은_403() throws Exception {
        String roomId = createRoom();
        String base = "/api/rooms/" + roomId;
        String msg = "들어갈 수 없는 방이에요.";
        mockMvc.perform(as(get(base + "/messages"), "rc_a")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(msg));
        mockMvc.perform(as(post(base + "/messages"), "rc_a").content("{\"content\":\"안녕\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(msg));
        mockMvc.perform(as(put(base + "/budget"), "rc_a").content("{\"budgetPerPerson\":1000}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(msg));
        mockMvc.perform(as(put(base + "/my-dates"), "rc_a").content("{\"days\":[]}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(msg));
        mockMvc.perform(as(post(base + "/tasks"), "rc_a").content("{\"title\":\"x\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(msg));
        mockMvc.perform(as(delete(base + "/wishes/1"), "rc_a")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(msg));
        // 없는 방도 같은 메시지
        mockMvc.perform(as(get("/api/rooms/00000000-0000-0000-0000-000000000000/messages"), "rc_a"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(msg));
    }

    @Test
    void 비로그인은_방_안의_기능도_401() throws Exception {
        mockMvc.perform(get("/api/rooms/abc/messages")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/rooms/abc/budget").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/rooms/abc/tasks").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 예산_날짜_할일_흐름과_방장_전용_403() throws Exception {
        String roomId = createRoom();
        String base = "/api/rooms/" + roomId;
        mockMvc.perform(post("/api/rooms/join/" + mapper.findRoom(roomId).getInviteToken())
                .sessionAttr(SessionConst.LOGIN_MEMBER, login("rc_a"))).andExpect(status().isOk());

        mockMvc.perform(as(put(base + "/budget"), "rc_a").content("{\"budgetPerPerson\":300000}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("방장이나 공동 방장만 할 수 있어요."));
        mockMvc.perform(as(put(base + "/budget"), "rc_owner").content("{\"budgetPerPerson\":-1}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(as(put(base + "/budget"), "rc_owner").content("{\"budgetPerPerson\":300000}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.budgetPerPerson").value(300000));

        String window = "{\"start\":\"2099-01-01\",\"end\":\"2099-01-05\"}";
        mockMvc.perform(as(put(base + "/date-window"), "rc_a").content(window))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("방장이나 공동 방장만 할 수 있어요."));
        mockMvc.perform(as(put(base + "/date-window"), "rc_owner").content(window))
                .andExpect(status().isOk()).andExpect(jsonPath("$.start").value("2099-01-01"));
        mockMvc.perform(as(put(base + "/date-window"), "rc_owner").content("{\"start\":\"엉뚱\",\"end\":\"2099-01-05\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(as(put(base + "/my-dates"), "rc_a").content("{\"days\":[\"2099-01-02\"]}"))
                .andExpect(status().isOk());

        // 성향·재촉·브리핑 라우팅 검증 (비멤버 403, 방장 재촉 400, 일반 멤버 재촉 200)
        mockMvc.perform(as(get(base + "/taste"), "rc_b")).andExpect(status().isForbidden());
        mockMvc.perform(as(get(base + "/taste"), "rc_a")).andExpect(status().isOk())
                .andExpect(jsonPath("$.members").isArray());
        mockMvc.perform(as(post(base + "/nudges"), "rc_owner").content("{\"topic\":\"DATES\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(as(post(base + "/nudges"), "rc_a").content("{\"topic\":\"DATES\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(as(get("/api/ai/rooms/" + roomId + "/briefing"), "rc_b"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/ai/rooms/" + roomId + "/briefing"), "rc_a"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.greeting").isString())
                .andExpect(jsonPath("$.contextNote").isString());

        mockMvc.perform(as(post(base + "/tasks"), "rc_a").content("{\"title\":\"숙소 예약\",\"assigneeId\":\"rc_b\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("방 멤버만 담당자가 될 수 있어요."));
        MvcResult t = mockMvc.perform(as(post(base + "/tasks"), "rc_a")
                .content("{\"title\":\"숙소 예약\",\"assigneeId\":\"rc_a\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.assigneeName").value("에이"))
                .andReturn();
        int taskId = JsonPath.read(t.getResponse().getContentAsString(), "$.taskId");
        mockMvc.perform(as(patch(base + "/tasks/" + taskId), "rc_owner").content("{\"done\":true,\"clearAssignee\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.done").value(true))
                .andExpect(jsonPath("$.assigneeId").doesNotExist());
        mockMvc.perform(as(delete(base + "/tasks/" + taskId), "rc_a")).andExpect(status().isOk());
    }

    @Test
    void 찜_담기_중복_좋아요() throws Exception {
        String roomId = createRoom();
        String base = "/api/rooms/" + roomId;
        Integer no = jdbc.queryForObject("SELECT no FROM attractions LIMIT 1", Integer.class);
        MvcResult w = mockMvc.perform(as(post(base + "/wishes"), "rc_owner")
                .content("{\"attractionNo\":" + no + ",\"memo\":\"꼭\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.likeCount").value(0)).andReturn();
        int wishId = JsonPath.read(w.getResponse().getContentAsString(), "$.wishId");
        mockMvc.perform(as(post(base + "/wishes"), "rc_owner").content("{\"attractionNo\":" + no + "}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("이미 찜한 장소예요."));
        mockMvc.perform(as(post(base + "/wishes"), "rc_owner").content("{\"attractionNo\":-1}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value("관광지를 찾을 수 없어요."));
        mockMvc.perform(as(put(base + "/wishes/" + wishId + "/like"), "rc_owner"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.likeCount").value(1))
                .andExpect(jsonPath("$.likedByMe").value(true));
        mockMvc.perform(as(put(base + "/wishes/" + wishId + "/like"), "rc_owner"))
                .andExpect(jsonPath("$.likeCount").value(1));
        mockMvc.perform(as(delete(base + "/wishes/" + wishId + "/like"), "rc_owner"))
                .andExpect(jsonPath("$.likeCount").value(0)).andExpect(jsonPath("$.likedByMe").value(false));
    }
}
