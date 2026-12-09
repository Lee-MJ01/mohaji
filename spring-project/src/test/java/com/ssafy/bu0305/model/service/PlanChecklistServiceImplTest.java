package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.Plan;
import com.ssafy.bu0305.model.dto.PlanChecklistItem;
import com.ssafy.bu0305.model.mapper.PlanChecklistMapper;
import com.ssafy.bu0305.model.mapper.PlanMapper;
import com.ssafy.bu0305.model.service.PlanChecklistService.BatchResult;
import com.ssafy.bu0305.model.service.PlanChecklistService.ItemInput;

@ExtendWith(MockitoExtension.class)
class PlanChecklistServiceImplTest {

    @Mock
    PlanMapper planMapper;
    @Mock
    PlanChecklistMapper checklistMapper;
    @InjectMocks
    PlanChecklistServiceImpl service;

    private static Member member(String id) {
        Member m = new Member();
        m.setUserId(id);
        return m;
    }

    private static Plan plan(int id, String ownerId) {
        Plan p = new Plan();
        p.setPlanId(id);
        p.setUserId(ownerId);
        return p;
    }

    @Test
    void 소유자만_체크리스트를_조회하고_추가할_수_있다() {
        Member owner = member("alice");
        Member other = member("bob");
        when(planMapper.selectById(10)).thenReturn(plan(10, "alice"));
        when(planMapper.isRoomProposal(10)).thenReturn(false);
        when(checklistMapper.selectByPlan(10)).thenReturn(List.of());

        assertTrue(service.list(owner, 10).isEmpty());

        ApiException ex = assertThrows(ApiException.class, () -> service.list(other, 10));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
    }

    @Test
    void 일괄_추가는_기존_중복과_빈_항목을_건너뛰고_순서를_이어서_저장한다() {
        Member owner = member("alice");
        PlanChecklistItem existing = new PlanChecklistItem();
        existing.setItemId(1);
        existing.setPlanId(10);
        existing.setTitle("신분증 챙기기");

        when(planMapper.lockPlan(10)).thenReturn(plan(10, "alice"));
        when(checklistMapper.selectByPlan(10)).thenReturn(List.of(existing));
        when(checklistMapper.maxSeq(10)).thenReturn(1);
        AtomicInteger seqId = new AtomicInteger(2);
        doAnswer(inv -> {
            PlanChecklistItem it = inv.getArgument(0);
            it.setItemId(seqId.getAndIncrement());
            return 1;
        }).when(checklistMapper).insert(any(PlanChecklistItem.class));

        BatchResult result = service.addBatch(owner, 10, List.of(
                new ItemInput(" 신분증 챙기기 ", "기본"),
                new ItemInput("  ", "기본"),
                new ItemInput("보조배터리", "기본"),
                new ItemInput("보조배터리", "기본"),
                new ItemInput("핫팩", "계절")));

        assertEquals(2, result.added().size());
        assertEquals(3, result.skippedCount());
        assertEquals("보조배터리", result.added().get(0).getTitle());
        assertEquals(2, result.added().get(0).getSeq());
        assertEquals("핫팩", result.added().get(1).getTitle());
        assertEquals(3, result.added().get(1).getSeq());
    }

    @Test
    void 항목_수정과_삭제는_같은_계획에_속한_항목만_허용한다() {
        Member owner = member("alice");
        PlanChecklistItem item = new PlanChecklistItem();
        item.setItemId(5);
        item.setPlanId(10);
        item.setTitle("우산");
        item.setChecked(false);

        PlanChecklistItem afterUpdate = new PlanChecklistItem();
        afterUpdate.setItemId(5);
        afterUpdate.setPlanId(10);
        afterUpdate.setTitle("우산");
        afterUpdate.setChecked(true);

        when(planMapper.selectById(10)).thenReturn(plan(10, "alice"));
        when(planMapper.isRoomProposal(10)).thenReturn(false);
        when(checklistMapper.selectById(5)).thenReturn(item, afterUpdate, afterUpdate);

        PlanChecklistItem updated = service.update(owner, 10, 5, null, true);
        assertEquals(true, updated.getChecked());
        verify(checklistMapper).update(eq(5), eq(null), eq(true));

        service.remove(owner, 10, 5);
        verify(checklistMapper).delete(5);

        PlanChecklistItem otherPlanItem = new PlanChecklistItem();
        otherPlanItem.setItemId(9);
        otherPlanItem.setPlanId(99);
        when(checklistMapper.selectById(9)).thenReturn(otherPlanItem);

        ApiException ex = assertThrows(ApiException.class, () -> service.remove(owner, 10, 9));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
    }

    @Test
    void 백_개를_넘으면_409_오류를_돌려준다() {
        Member owner = member("alice");
        when(planMapper.lockPlan(10)).thenReturn(plan(10, "alice"));
        when(checklistMapper.countByPlan(10)).thenReturn(100);

        ApiException ex = assertThrows(ApiException.class, () -> service.add(owner, 10, "여벌 옷", "계절"));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }
}
