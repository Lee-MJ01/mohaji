package com.ssafy.bu0305.model.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.model.dto.Plan;
import com.ssafy.bu0305.model.mapper.PlanMapper;

import tools.jackson.databind.json.JsonMapper;

class PlanPrivacyTest {

    private static final String[] PRIVATE_FIELDS =
            { "origin", "returnTo", "returnMode", "returnLegMode", "returnLegChoice" };

    @Test
    void 공개와_관리자_SQL에는_출발지와_귀가_컬럼이_없다() throws Exception {
        Configuration config = new Configuration();
        config.getTypeAliasRegistry().registerAlias(Plan.class);
        String resource = "mappers/PlanMapper.xml";
        try (var xml = Resources.getResourceAsStream(resource)) {
            new XMLMapperBuilder(xml, config, resource, config.getSqlFragments()).parse();
        }
        Map<String, Object> params = Map.of("sort", "latest", "keyword", "", "size", 12, "offset", 0);
        for (String method : List.of("selectPublic", "selectAdminPlans")) {
            assertThat(sql(config, method, params))
                    .doesNotContain("p.origin", "p.return_to", "p.return_mode", "p.return_leg_mode", "p.return_leg_choice");
        }
        assertThat(sql(config, "selectMine", "owner")).contains("p.origin", "p.return_to", "p.return_mode");
    }

    @Test
    void SQL에서_빠진_위치_값은_목록_JSON에도_없다() {
        var json = JsonMapper.builder().build().valueToTree(List.of(new Plan()));
        for (String field : PRIVATE_FIELDS) {
            assertThat(json.get(0).has(field)).as(field).isFalse();
        }
    }

    private static String sql(Configuration config, String method, Object params) {
        return config.getMappedStatement(PlanMapper.class.getName() + "." + method).getBoundSql(params).getSql();
    }
}
