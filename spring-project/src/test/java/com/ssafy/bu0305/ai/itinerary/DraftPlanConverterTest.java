package com.ssafy.bu0305.ai.itinerary;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Alt;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Day;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Item;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Region;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.PlanItem;
import com.ssafy.bu0305.model.dto.PlanRequest;

class DraftPlanConverterTest {

    @Test
    void usesOptionalPlanTitleAndRejectsTooLongTitle() {
        ItineraryDraft draft = draft("부산 2박 3일", null, 3, null, oneItem());

        assertEquals("[AI검증] 부산", DraftPlanConverter.toRequest(draft, null, " [AI검증] 부산 ").getTitle());
        assertEquals("부산 2박 3일", DraftPlanConverter.toRequest(draft, null, " ").getTitle());
        assertThrows(ApiException.class, () -> DraftPlanConverter.toRequest(draft, null, "가".repeat(101)));
    }

    private static final LocalDate D1 = LocalDate.of(2026, 5, 1);

    private static Item item(int seq, int no, String time, int stay, String reason, Alt alt) {
        return new Item(seq, no, "장소" + no, "관광지", time, stay, reason, alt);
    }

    private static ItineraryDraft draft(String title, Region region, int people, List<String> assumptions,
            List<Day> days) {
        return new ItineraryDraft("d", "c", title, region, D1, D1.plusDays(1), people, assumptions, "AI", days,
                List.of(), List.of(), null, false);
    }

    private static List<Day> oneItem() {
        return List.of(new Day(1, D1, null, List.of(item(1, 10, "09:00", 60, "좋아요", null))));
    }

    private static ApiException bad(ItineraryDraft d) {
        ApiException e = assertThrows(ApiException.class, () -> DraftPlanConverter.toRequest(d, null));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        return e;
    }

    @Test
    void 제목은_초안_제목_지역_기본_순서() {
        Region r = new Region(6, null, "부산");
        assertEquals("나의 부산", DraftPlanConverter.toRequest(draft("  나의 부산 ", r, 0, null, oneItem()), null).getTitle());
        assertEquals("부산 여행", DraftPlanConverter.toRequest(draft("  ", r, 0, null, oneItem()), null).getTitle());
        assertEquals("AI 추천 여행", DraftPlanConverter.toRequest(draft(null, null, 0, null, oneItem()), null).getTitle());
        assertEquals("AI 추천 여행",
                DraftPlanConverter.toRequest(draft(null, new Region(6, null, " "), 0, null, oneItem()), null).getTitle());
    }

    @Test
    void 제목은_100자로_자른다() {
        PlanRequest req = DraftPlanConverter.toRequest(draft("가".repeat(150), null, 0, null, oneItem()), null);
        assertEquals(100, req.getTitle().length());
    }

    @Test
    void 날짜가_없으면_400() {
        ItineraryDraft d = new ItineraryDraft("d", "c", "t", null, null, D1, 0, null, "AI", oneItem(), List.of(),
                List.of(), null, false);
        assertEquals("날짜가 정해지지 않은 일정은 저장할 수 없어요.", bad(d).getMessage());
        ItineraryDraft d2 = new ItineraryDraft("d", "c", "t", null, D1, null, 0, null, "AI", oneItem(), List.of(),
                List.of(), null, false);
        assertEquals("날짜가 정해지지 않은 일정은 저장할 수 없어요.", bad(d2).getMessage());
    }

    private static ItineraryDraft undated() {
        return new ItineraryDraft("d", "c", "부산 2박 3일", null, null, null, 2,
                List.of(RequestNormalizer.UNDATED_ASSUMPTION), "AI",
                List.of(new Day(1, null, null, oneItem().getFirst().items()),
                        new Day(2, null, null, List.of()), new Day(3, null, null, List.of())),
                List.of(), List.of(), null, true);
    }

    @Test
    void 날짜_미정_초안은_고른_시작일과_일차_수로_저장한다() {
        LocalDate start = LocalDate.now(ZoneId.of("Asia/Seoul")).plusDays(1);
        PlanRequest req = DraftPlanConverter.toRequest(undated(), start);
        assertEquals(start, req.getStartDate());
        assertEquals(start.plusDays(2), req.getEndDate());
        assertFalse(req.getMemo().contains(RequestNormalizer.UNDATED_ASSUMPTION));
    }

    @Test
    void 날짜_미정_초안은_시작일_누락과_과거를_거절한다() {
        assertEquals("언제 떠나는지 골라 주세요.", bad(undated()).getMessage());
        LocalDate yesterday = LocalDate.now(ZoneId.of("Asia/Seoul")).minusDays(1);
        ApiException e = assertThrows(ApiException.class, () -> DraftPlanConverter.toRequest(undated(), yesterday));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals("지난 날짜는 고를 수 없어요.", e.getMessage());
    }

    @Test
    void 날짜가_있는_초안은_기간을_유지하며_새_시작일로_옮긴다() {
        LocalDate start = LocalDate.now(ZoneId.of("Asia/Seoul")).plusDays(21);
        PlanRequest req = DraftPlanConverter.toRequest(draft("t", null, 0, null, oneItem()), start);
        assertEquals(start, req.getStartDate());
        assertEquals(start.plusDays(1), req.getEndDate());
    }

    @Test
    void 기본_필드는_비공개_빈_블록_예산_없음() {
        PlanRequest req = DraftPlanConverter.toRequest(draft("t", null, 0, null, oneItem()), null);
        assertEquals(D1, req.getStartDate());
        assertEquals(D1.plusDays(1), req.getEndDate());
        assertFalse(req.getIsPublic());
        assertTrue(req.getRegions().isEmpty());
        assertTrue(req.getTransits().isEmpty());
        assertNull(req.getBudget());
        assertNull(req.getDefaultMode());
        assertNull(req.getDayStart());
    }

    @Test
    void 방문_시각은_저장하지_않는다() {
        // 계획 편집기는 visit_time 을 '고정 도착 시각'으로 보고 늦음 경고를 낸다 → AI 시각은 넣지 않고 화면이 계산하게 둔다
        List<Day> days = List.of(new Day(1, D1, null, List.of(item(1, 1, "09:30", 0, null, null),
                item(2, 2, "오전", 0, null, null), item(3, 3, null, 0, null, null))));
        List<PlanItem> items = DraftPlanConverter.toRequest(draft("t", null, 0, null, days), null).getItems();
        items.forEach(it -> assertNull(it.getVisitTime()));
    }

    @Test
    void 머무는_시간은_1에서_1440만() {
        List<Day> days = List.of(new Day(1, D1, null, List.of(item(1, 1, null, 0, null, null),
                item(2, 2, null, -5, null, null), item(3, 3, null, 1, null, null),
                item(4, 4, null, 1440, null, null), item(5, 5, null, 1441, null, null))));
        List<PlanItem> items = DraftPlanConverter.toRequest(draft("t", null, 0, null, days), null).getItems();
        assertNull(items.get(0).getStayMinutes());
        assertNull(items.get(1).getStayMinutes());
        assertEquals(1, items.get(2).getStayMinutes());
        assertEquals(1440, items.get(3).getStayMinutes());
        assertNull(items.get(4).getStayMinutes());
    }

    @Test
    void 장소_메모는_이유와_실내_대안_300자_빈값은_null() {
        List<Day> days = List.of(new Day(1, D1, null, List.of(
                item(1, 1, null, 0, "경치가 좋아요", new Alt(9, "박물관")),
                item(2, 2, null, 0, "그냥 좋아요", null),
                item(3, 3, null, 0, " ", null),
                item(4, 4, null, 0, null, null),
                item(5, 5, null, 0, "가".repeat(400), null),
                item(6, 6, null, 0, null, new Alt(9, "박물관")))));
        List<PlanItem> items = DraftPlanConverter.toRequest(draft("t", null, 0, null, days), null).getItems();
        assertEquals("경치가 좋아요 (비 오면: 박물관)", items.get(0).getMemo());
        assertEquals("그냥 좋아요", items.get(1).getMemo());
        assertNull(items.get(2).getMemo());
        assertNull(items.get(3).getMemo());
        assertEquals(300, items.get(4).getMemo().length());
        assertEquals("(비 오면: 박물관)", items.get(5).getMemo());
    }

    @Test
    void 계획_메모는_인원과_가정_1000자() {
        PlanRequest req = DraftPlanConverter
                .toRequest(draft("t", null, 3, List.of("봄 기준", "차량 이용"), oneItem()), null);
        assertEquals("AI 도우미가 만든 일정이에요.\n인원 3명\n- 봄 기준\n- 차량 이용", req.getMemo());

        assertEquals("AI 도우미가 만든 일정이에요.",
                DraftPlanConverter.toRequest(draft("t", null, 0, null, oneItem()), null).getMemo());

        PlanRequest big = DraftPlanConverter.toRequest(draft("t", null, 2, List.of("가".repeat(2000)), oneItem()), null);
        assertEquals(1000, big.getMemo().length());
    }

    @Test
    void Day와_seq_순으로_정렬한다() {
        List<Day> days = List.of(
                new Day(2, D1.plusDays(1), null, List.of(item(1, 21, null, 0, null, null))),
                new Day(1, D1, null, List.of(item(2, 12, null, 0, null, null), item(1, 11, null, 0, null, null))));
        List<PlanItem> items = DraftPlanConverter.toRequest(draft("t", null, 0, null, days), null).getItems();
        assertEquals(List.of(11, 12, 21), items.stream().map(PlanItem::getAttractionNo).toList());
        assertEquals(List.of(1, 1, 2), items.stream().map(PlanItem::getDayNo).toList());
    }

    @Test
    void attractionNo_0이하는_건너뛴다() {
        List<Day> days = List.of(new Day(1, D1, null, List.of(item(1, 0, null, 0, null, null),
                item(2, -3, null, 0, null, null), item(3, 7, null, 0, null, null))));
        List<PlanItem> items = DraftPlanConverter.toRequest(draft("t", null, 0, null, days), null).getItems();
        assertEquals(1, items.size());
        assertEquals(7, items.get(0).getAttractionNo());
    }

    @Test
    void 장소가_없으면_400() {
        assertEquals("담긴 장소가 없어 저장할 수 없어요.", bad(draft("t", null, 0, null, List.of())).getMessage());
        assertEquals("담긴 장소가 없어 저장할 수 없어요.", bad(draft("t", null, 0, null, null)).getMessage());
        assertEquals("담긴 장소가 없어 저장할 수 없어요.", bad(draft("t", null, 0, null,
                List.of(new Day(1, D1, null, null), new Day(2, D1, null, List.of(item(1, 0, null, 0, null, null))))))
                .getMessage());
    }
}
