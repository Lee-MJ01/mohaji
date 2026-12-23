package com.ssafy.bu0305.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;

import com.ssafy.bu0305.ai.resource.ToolTrace;
import com.ssafy.bu0305.model.dto.Sido;

class AiToolSupportTest {

    static List<Sido> sidos() {
        return List.of(sido(1, "서울"), sido(6, "부산"), sido(32, "강원특별자치도"), sido(39, "제주도"), sido(31, "경기도"),
                sido(35, "경상북도"), sido(36, "경상남도"), sido(37, "전북특별자치도"),
                sido(38, "전라남도"));
    }

    static Sido sido(int code, String name) {
        Sido s = new Sido();
        s.setSidoCode(code);
        s.setSidoName(name);
        return s;
    }

    @Test
    void 시도_이름은_앞_2글자로도_매칭된다() {
        assertThat(AiToolSupport.matchSidoCode("강원", sidos())).isEqualTo(32);
        assertThat(AiToolSupport.matchSidoCode("제주", sidos())).isEqualTo(39);
        assertThat(AiToolSupport.matchSidoCode("서울", sidos())).isEqualTo(1);
        assertThat(AiToolSupport.matchSidoCode("경기", sidos())).isEqualTo(31);
        assertThat(AiToolSupport.matchSidoCode("제주도", sidos())).isEqualTo(39);
    }

    @Test
    void 줄임말과_옛_이름도_제_시도로_매칭된다() {
        assertThat(AiToolSupport.matchSidoCode("전남", sidos())).isEqualTo(38);
        assertThat(AiToolSupport.matchSidoCode("경남", sidos())).isEqualTo(36);
        assertThat(AiToolSupport.matchSidoCode("경북", sidos())).isEqualTo(35);
        assertThat(AiToolSupport.matchSidoCode("전북", sidos())).isEqualTo(37);
        assertThat(AiToolSupport.matchSidoCode("전라북도", sidos())).isEqualTo(37); // 전에는 전라남도가 나왔다
        assertThat(AiToolSupport.matchSidoCode("경상", sidos())).isNull(); // 남도·북도 중 하나로 정할 수 없다
    }

    @Test
    void 모르는_지역과_빈_값은_null() {
        assertThat(AiToolSupport.matchSidoCode("해운대", sidos())).isNull();
        assertThat(AiToolSupport.matchSidoCode(" ", sidos())).isNull();
        assertThat(AiToolSupport.matchSidoCode(null, sidos())).isNull();
    }

    @Test
    void 유형_이름은_콘텐츠_유형_코드로() {
        assertThat(AiToolSupport.matchContentType("숙박")).isEqualTo(32);
        assertThat(AiToolSupport.matchContentType("호텔")).isEqualTo(32);
        assertThat(AiToolSupport.matchContentType("음식점")).isEqualTo(39);
        assertThat(AiToolSupport.matchContentType("맛집")).isEqualTo(39);
        assertThat(AiToolSupport.matchContentType("축제공연행사")).isEqualTo(15);
        assertThat(AiToolSupport.matchContentType("쇼핑")).isEqualTo(38);
        assertThat(AiToolSupport.matchContentType("레포츠")).isEqualTo(28);
        assertThat(AiToolSupport.matchContentType("문화시설")).isEqualTo(14);
        assertThat(AiToolSupport.matchContentType("여행코스")).isEqualTo(25);
        assertThat(AiToolSupport.matchContentType("관광지")).isEqualTo(12);
        assertThat(AiToolSupport.matchContentType("우주")).isNull();
        assertThat(AiToolSupport.matchContentType(null)).isNull();
    }

    @Test
    void args는_null_값을_허용한다() {
        Map<String, Object> m = AiToolSupport.args("region", null, "keyword", "해운대");
        assertThat(m).containsEntry("keyword", "해운대").containsKey("region");
        assertThat(m.get("region")).isNull();
    }

    @Test
    void ToolContext가_없어도_trace와_userId를_안전하게_꺼낸다() {
        assertThat(AiToolSupport.trace(null)).isNotNull();
        assertThat(AiToolSupport.loginUserId(null)).isNull();

        ToolTrace trace = new ToolTrace();
        ToolContext ctx = new ToolContext(Map.of(AiToolSupport.TRACE, trace, AiToolSupport.LOGIN_USER_ID, "ssafy"));
        assertThat(AiToolSupport.trace(ctx)).isSameAs(trace);
        assertThat(AiToolSupport.loginUserId(ctx)).isEqualTo("ssafy");
    }
}
