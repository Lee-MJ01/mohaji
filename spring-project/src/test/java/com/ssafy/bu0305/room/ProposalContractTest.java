package com.ssafy.bu0305.room;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.*;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.*;
import com.ssafy.bu0305.model.mapper.PlanItemMapper;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** 브라우저 테스트와 같은 fixture에서 각 op의 결과와 거절 직전 상태를 비교한다. */
class ProposalContractTest {
    private final JsonMapper json = JsonMapper.builder().findAndAddModules().build();
    record Fixture(Map<String,Attraction> attractions,List<Scenario> cases) {}
    record Scenario(String name,Map<String,Object> before,List<Map<String,Object>> ops,
                    Map<String,Object> after,String error,Integer errorAt,String scope) {}

    @TestFactory Stream<DynamicTest> sharedCases() {
        var source = getClass().getResourceAsStream("/room-ops/cases.json");
        var fixture=json.readValue(source,Fixture.class);
        return fixture.cases().stream().filter(c->!"plan".equals(c.scope())).map(c->DynamicTest.dynamicTest(c.name(),()->run(fixture,c)));
    }

    void run(Fixture fixture,Scenario c) {
        var mapper=mock(PlanItemMapper.class);
        fixture.attractions().forEach((id,a)->when(mapper.selectAreas(List.of(Integer.valueOf(id)))).thenReturn(List.of(a)));
        var editor=new ProposalEditor(mapper,json);
        var before=c.before();
        int count=(int)before.get("dayCount");
        var doc=new ProposalDocument(new PlanDetail(new Plan(),List.of(),List.of(),List.of(),false),count,json);
        doc.plan.putAll(json.convertValue(before.get("plan"),new TypeReference<Map<String,Object>>(){}));
        doc.days.clear();
        doc.days.addAll(json.convertValue(before.get("days"),new TypeReference<List<List<ProposalDocument.Block>>>(){}));
        doc.days.stream().flatMap(List::stream).flatMap(b->b.items.stream()).forEach(i->{
            var a=fixture.attractions().get(String.valueOf(i.getAttractionNo()));
            if(a!=null){i.setAreaCode(a.getAreaCode());i.setSiGunGuCode(a.getSiGunGuCode());}
        });
        doc.dayStarts.clear();
        doc.dayStarts.addAll(json.convertValue(before.get("dayStarts"),new TypeReference<List<String>>(){}));
        doc.transits.putAll(json.convertValue(before.get("transits"),new TypeReference<Map<String,PlanTransit>>(){}));
        for(int i=0;i<c.ops().size();i++) {
            var op=c.ops().get(i);
            if(c.error()!=null && i==(c.errorAt()==null?c.ops().size()-1:c.errorAt())) {
                compare(c.after(),doc);
                var e=assertThrows(ApiException.class,()->editor.apply(doc,op));
                assertEquals("TARGET_GONE".equals(c.error())?409:400,e.getStatus().value());
                return;
            }
            editor.apply(doc,op);
        }
        compare(c.after(),doc);
    }

    private void compare(Map<String,Object> expected,ProposalDocument doc) {
        if(expected==null)return;
        Map<String,Object> actual=json.convertValue(doc.snapshot(0,1),new TypeReference<>(){});
        assertEquals(((Map<?,?>)expected.get("transits")).keySet(),((Map<?,?>)actual.get("transits")).keySet());
        compareFields(expected,actual);
    }
    private void compareFields(Object expected,Object actual) {
        if(expected instanceof Map<?,?> fields) {
            assertInstanceOf(Map.class,actual);
            for(var e:fields.entrySet()) compareFields(e.getValue(),((Map<?,?>)actual).get(e.getKey()));
        } else if(expected instanceof List<?> values) {
            var results=assertInstanceOf(List.class,actual);
            assertEquals(values.size(),results.size());
            for(int i=0;i<values.size();i++) compareFields(values.get(i),results.get(i));
        } else assertEquals(expected,actual);
    }
}
