package com.ssafy.bu0305.ai.itinerary;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Day;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Item;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Move;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Region;
import com.ssafy.bu0305.model.dto.PlanRequest;
import com.ssafy.bu0305.model.dto.PlanTransit;

import tools.jackson.databind.json.JsonMapper;

/** U7/U8: 여러 도시 초안의 이동편 변환과 옛 초안 JSON 역직렬화 단위 테스트 */
class DraftPlanConverterMultiCityTest {

    private static final LocalDate D1 = LocalDate.of(2026, 5, 1);

    private static ItineraryDraft multiCityDraft(List<Move> moves, boolean undated) {
        List<Region> dayRegions = List.of(
                new Region(1, null, "서울"),
                new Region(6, null, "부산"),
                new Region(1, null, "서울"));
        List<Day> days = List.of(
                new Day(1, undated ? null : D1, null, List.of(
                        new Item(1, 10, "경복궁", "관광지", "10:00", 90, "대표 궁궐", null))),
                new Day(2, undated ? null : D1.plusDays(1), null, List.of(
                        new Item(1, 20, "해운대", "관광지", "12:00", 90, "바다 산책", null))),
                new Day(3, undated ? null : D1.plusDays(2), null, List.of(
                        new Item(1, 30, "북촌한옥마을", "관광지", "13:00", 90, "한옥 골목", null))));
        return new ItineraryDraft(
                "d-mc", "c-mc", "서울 → 부산 → 서울 2박 3일", new Region(1, null, "서울 → 부산 → 서울"),
                undated ? null : D1, undated ? null : D1.plusDays(2), 2, List.of(), "AI", days,
                List.of(), List.of(), null, undated, null, null, "TRANSIT", null, null, null,
                dayRegions, moves);
    }

    @Test
    void 여러_도시_이동편을_PlanTransit과_toDayNo_시각으로_변환한다() {
        Move toBusan = new Move(2, "서울", "부산", "TRAIN", "KTX", "011",
                "NAT010000", "서울역", "NAT014445", "부산역", "08:00", "10:40", 160, 59800, false, true);
        Move toSeoul = new Move(3, "부산", "서울", "EXPRESS", "우등고속", null,
                "NAEK700", "부산종합버스터미널", "NAEK010", "서울경부", "09:00", "13:30", 270, 36000, false, false);

        PlanRequest req = DraftPlanConverter.toRequest(multiCityDraft(List.of(toSeoul, toBusan), false), null);

        assertEquals(2, req.getTransits().size());
        PlanTransit first = req.getTransits().get(0);
        assertNull(first.getToRegionIdx());
        assertEquals(2, first.getToDayNo());
        assertEquals("TRAIN", first.getMode());
        assertEquals("KTX", first.getCarrier());
        assertEquals("011", first.getVehicleNo());
        assertEquals("NAT010000", first.getFromId());
        assertEquals("서울역", first.getFromName());
        assertEquals("NAT014445", first.getToId());
        assertEquals("부산역", first.getToName());
        assertEquals(LocalDateTime.of(2026, 5, 2, 8, 0), first.getDepTime());
        assertEquals(LocalDateTime.of(2026, 5, 2, 10, 40), first.getArrTime());
        assertEquals(160, first.getMinutes());
        assertEquals(59800, first.getFare());

        PlanTransit second = req.getTransits().get(1);
        assertEquals(3, second.getToDayNo());
        assertEquals("EXPRESS", second.getMode());
        assertEquals(LocalDateTime.of(2026, 5, 3, 9, 0), second.getDepTime());
        assertEquals(LocalDateTime.of(2026, 5, 3, 13, 30), second.getArrTime());
    }

    @Test
    void 어림값_이동편은_시각_역_요금을_비우고_mode와_minutes만_담는다() {
        Move est = new Move(2, "부산", "제주", "AIR", "가상항공", "999",
                "GMP", "김포", "CJU", "제주", "09:00", "10:10", 70, 80000, true, false);

        PlanRequest req = DraftPlanConverter.toRequest(multiCityDraft(List.of(est), false), null);

        assertEquals(1, req.getTransits().size());
        PlanTransit t = req.getTransits().get(0);
        assertEquals(2, t.getToDayNo());
        assertEquals("AIR", t.getMode());
        assertEquals(70, t.getMinutes());
        assertNull(t.getCarrier());
        assertNull(t.getVehicleNo());
        assertNull(t.getFromId());
        assertNull(t.getFromName());
        assertNull(t.getToId());
        assertNull(t.getToName());
        assertNull(t.getDepTime());
        assertNull(t.getArrTime());
        assertNull(t.getFare());
    }

    @Test
    void 날짜_미정_초안은_고른_시작일_기준으로_이동_시각을_계산한다() {
        LocalDate chosen = LocalDate.now(ZoneId.of("Asia/Seoul")).plusDays(5);
        Move toBusan = new Move(2, "서울", "부산", "TRAIN", "KTX", "005",
                "S1", "서울역", "B1", "부산역", "08:30", "11:10", 160, 59800, false, true);

        PlanRequest req = DraftPlanConverter.toRequest(multiCityDraft(List.of(toBusan), true), chosen);

        PlanTransit t = req.getTransits().get(0);
        assertEquals(LocalDateTime.of(chosen.plusDays(1), java.time.LocalTime.of(8, 30)), t.getDepTime());
        assertEquals(LocalDateTime.of(chosen.plusDays(1), java.time.LocalTime.of(11, 10)), t.getArrTime());
    }

    @Test
    void 옛_초안_JSON은_dayRegions와_moves가_없어도_null로_읽힌다() {
        String legacyJson = """
                {
                  "draftId": "legacy-1",
                  "conversationId": "conv-1",
                  "title": "부산 1박 2일",
                  "region": {"sidoCode": 6, "gugunCode": null, "name": "부산"},
                  "startDate": "2026-05-01",
                  "endDate": "2026-05-02",
                  "people": 2,
                  "assumptions": [],
                  "mode": "AI",
                  "days": [
                    {"dayNo": 1, "date": "2026-05-01", "weather": null, "items": [
                      {"seq": 1, "attractionNo": 10, "name": "해운대", "contentType": "관광지", "time": "10:00", "stayMin": 90, "reason": "바다", "indoorAlt": null}
                    ]}
                  ],
                  "issues": [],
                  "warnings": [],
                  "createdAt": "2026-04-01T10:00:00",
                  "undated": false
                }
                """;
        JsonMapper mapper = JsonMapper.builder().findAndAddModules().build();
        ItineraryDraft parsed = mapper.readValue(legacyJson, ItineraryDraft.class);

        assertNull(parsed.dayRegions());
        assertNull(parsed.moves());
        assertFalse(parsed.multiCity());
        PlanRequest req = DraftPlanConverter.toRequest(parsed, null);
        assertTrue(req.getTransits().isEmpty());
        assertEquals(1, req.getItems().size());
    }
}
