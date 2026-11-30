package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.Plan;
import com.ssafy.bu0305.model.dto.PlanItem;
import com.ssafy.bu0305.model.dto.PlanRequest;
import com.ssafy.bu0305.model.mapper.PlanItemMapper;
import com.ssafy.bu0305.model.mapper.PlanMapper;

@ExtendWith(MockitoExtension.class)
class PlanServiceImplTest {

    @Mock
    PlanMapper planMapper;
    @Mock
    PlanItemMapper planItemMapper;
    @InjectMocks
    PlanServiceImpl service;

    private Member member(String id) {
        Member m = new Member();
        m.setUserId(id);
        m.setRole("USER");
        return m;
    }

    private PlanItem item(int day, int no) {
        PlanItem it = new PlanItem();
        it.setDayNo(day);
        it.setSeq(99);
        it.setAttractionNo(no);
        return it;
    }

    private PlanRequest request(LocalDate start, LocalDate end, PlanItem... items) {
        PlanRequest r = new PlanRequest();
        r.setTitle("서울 여행");
        r.setStartDate(start);
        r.setEndDate(end);
        r.setItems(new ArrayList<>(List.of(items)));
        return r;
    }

    private Plan plan(int id, String owner, boolean isPublic) {
        Plan p = new Plan();
        p.setPlanId(id);
        p.setUserId(owner);
        p.setIsPublic(isPublic);
        p.setStartDate(LocalDate.of(2026, 12, 20));
        p.setEndDate(LocalDate.of(2026, 12, 22));
        return p;
    }

    private void assertBadRequest(PlanRequest req, String message) {
        ApiException e = assertThrows(ApiException.class, () -> service.create(member("ssafy"), req));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals(message, e.getMessage());
    }

    @Test
    void 도착일이_출발일보다_빠르면_400() {
        assertBadRequest(request(LocalDate.of(2026, 12, 22), LocalDate.of(2026, 12, 20)), "도착일이 출발일보다 빨라요.");
    }

    @Test
    void 기간이_31일이면_400_30일은_통과() {
        assertBadRequest(request(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)), "여행 기간은 30일까지예요.");

        when(planMapper.insert(any())).thenAnswer(inv -> {
            ((Plan) inv.getArgument(0)).setPlanId(5);
            return 1;
        });
        service.create(member("ssafy"), request(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 30)));
        verify(planMapper).insert(any());
    }

    @Test
    void 없는_관광지가_있으면_400() {
        when(planItemMapper.countExisting(anyCollection())).thenReturn(1); // 요청은 2곳
        PlanRequest req = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 22), item(1, 10), item(1, 11));

        assertBadRequest(req, "없는 관광지가 있어요.");
    }

    @Test
    void 일차가_기간을_벗어나면_400() {
        assertBadRequest(request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 21), item(3, 10)),
                "일정 일차가 여행 기간을 벗어났어요.");
    }

    @Test
    void seq는_서버가_Day별로_1부터_다시_매긴다() {
        when(planItemMapper.countExisting(anyCollection())).thenReturn(3);
        when(planMapper.insert(any())).thenAnswer(inv -> {
            ((Plan) inv.getArgument(0)).setPlanId(7);
            return 1;
        });
        PlanRequest req = request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 22),
                item(2, 10), item(1, 11), item(2, 12));

        service.create(member("ssafy"), req);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PlanItem>> captor = ArgumentCaptor.forClass(List.class);
        verify(planItemMapper).insertBatch(anyInt(), captor.capture());
        List<PlanItem> saved = captor.getValue();
        assertEquals(1, saved.get(0).getSeq()); // 2일차 첫 번째
        assertEquals(1, saved.get(1).getSeq()); // 1일차 첫 번째
        assertEquals(2, saved.get(2).getSeq()); // 2일차 두 번째
    }

    @Test
    void 타인의_계획을_수정하면_403() {
        when(planMapper.selectById(1)).thenReturn(plan(1, "ssafy", true));

        ApiException e = assertThrows(ApiException.class, () -> service.update(member("traveler1"), 1,
                request(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 22))));

        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
    }

    @Test
    void 비공개_계획을_타인이_조회하면_403_소유자는_가능() {
        when(planMapper.selectById(2)).thenReturn(plan(2, "ssafy", false));

        ApiException e = assertThrows(ApiException.class, () -> service.get(2, member("traveler1")));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
        assertThrows(ApiException.class, () -> service.get(2, null));

        assertEquals(true, service.get(2, member("ssafy")).isMine());
    }

    @Test
    void 비공개_계획은_관리자라도_사용자_API로는_403() {
        when(planMapper.selectById(2)).thenReturn(plan(2, "ssafy", false));
        Member admin = member("admin");
        admin.setRole("ADMIN");

        ApiException e = assertThrows(ApiException.class, () -> service.get(2, admin));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
    }

    @Test
    void 공개_계획은_비로그인도_조회할_수_있다() {
        when(planMapper.selectById(3)).thenReturn(plan(3, "ssafy", true));

        assertEquals(false, service.get(3, null).isMine());
    }

    @Test
    void 없는_계획은_404() {
        when(planMapper.selectById(anyInt())).thenReturn(null);

        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.get(9, null)).getStatus());
    }
}
