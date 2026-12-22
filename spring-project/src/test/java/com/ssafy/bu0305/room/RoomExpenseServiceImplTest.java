package com.ssafy.bu0305.room;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.service.FileStorageService;
import com.ssafy.bu0305.room.dto.ExpenseRequest;
import com.ssafy.bu0305.room.dto.RoomExpense;
import com.ssafy.bu0305.room.dto.RoomExpenseShare;
import com.ssafy.bu0305.room.dto.RoomExpenseSummary;
import com.ssafy.bu0305.room.dto.RoomMember;
import com.ssafy.bu0305.room.dto.TripRoom;
import com.ssafy.bu0305.room.event.RoomEventPublisher;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** 여행방 지출 기록 및 N분의 1 정산 단위 테스트 (F2) */
@ExtendWith(MockitoExtension.class)
class RoomExpenseServiceImplTest {

    @Test
    void 요청_JSON의_소수_금액을_정수로_잘라내지_않는다() {
        var mapper = JsonMapper.builder().build();
        assertThrows(JacksonException.class, () -> mapper.readValue("{\"amount\":1.5}", ExpenseRequest.class));
        assertThrows(JacksonException.class, () -> mapper.readValue("{\"shares\":{\"u1\":1.5}}", ExpenseRequest.class));
    }

    @Mock
    RoomExpenseMapper expenseMapper;
    @Mock
    TripRoomMapper roomMapper;
    @Mock
    RoomAccess access;
    @Mock
    RoomEventPublisher publisher;
    @Mock
    FileStorageService fileStorage;
    @Mock
    ReceiptFiles receiptFiles;

    RoomExpenseServiceImpl service;

    TripRoom room;
    List<RoomMember> members;

    @BeforeEach
    void setUp() {
        var receiptValidation = new ReceiptFiles(access, roomMapper, expenseMapper, fileStorage,
                org.mockito.Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class));
        org.mockito.Mockito.lenient().when(receiptFiles.validateAttachment(any(), any(), any()))
                .thenAnswer(call -> receiptValidation.validateAttachment(
                        call.getArgument(0), call.getArgument(1), call.getArgument(2)));
        service = new RoomExpenseServiceImpl(expenseMapper, roomMapper, access, publisher, receiptFiles);
        room = new TripRoom();
        room.setRoomId("room-1");
        room.setBudgetPerPerson(200_000);
        members = List.of(member("u1", "민수"), member("u2", "지영"), member("u3", "현우"));
    }

    private RoomMember member(String id, String name) {
        RoomMember m = new RoomMember();
        m.setRoomId("room-1");
        m.setUserId(id);
        m.setUserName(name);
        return m;
    }

    @ParameterizedTest
    @ValueSource(ints = {12_000, 12_001, 1})
    void add_equalSplitWithRemainder_sumsExactlyToAmount(int amount) {
        when(access.requireMember("room-1", "u1", true)).thenReturn(room);
        when(expenseMapper.countExpenses("room-1")).thenReturn(0);
        when(roomMapper.listMembers("room-1")).thenReturn(members);
        when(roomMapper.findMember("room-1", "u1")).thenReturn(members.get(0));
        doAnswer(inv -> {
            RoomExpense e = inv.getArgument(0);
            e.setExpenseId(10);
            return 1;
        }).when(expenseMapper).insertExpense(any(RoomExpense.class));
        RoomExpense stored = new RoomExpense();
        stored.setExpenseId(10);
        stored.setRoomId("room-1");
        stored.setAmount(amount);
        when(expenseMapper.findExpense(10)).thenReturn(stored);
        when(expenseMapper.listSharesByExpense(10)).thenReturn(List.of());

        service.add("room-1", "u1", new ExpenseRequest("u1", "광안리 횟집", "FOOD", amount,
                LocalDate.of(2026, 12, 20), "신선함", List.of("u1", "u2", "u3"), null, null));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<RoomExpenseShare>> captor = ArgumentCaptor.forClass(List.class);
        verify(expenseMapper).insertShares(eq(10), captor.capture());
        List<RoomExpenseShare> shares = captor.getValue();
        assertEquals(3, shares.size());
        assertEquals(amount / 3 + amount % 3, shares.get(0).getShareAmount());
        assertEquals(amount / 3, shares.get(1).getShareAmount());
        assertEquals(amount / 3, shares.get(2).getShareAmount());
        assertEquals(amount, shares.stream().mapToInt(RoomExpenseShare::getShareAmount).sum());
        verify(publisher).publish(eq("EXPENSE_CHANGED"), eq("room-1"), any(), any());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void add_rejectsNonPositiveAmount(int amount) {
        when(access.requireMember("room-1", "u1", true)).thenReturn(room);
        when(roomMapper.listMembers("room-1")).thenReturn(members);
        ApiException ex = assertThrows(ApiException.class, () -> service.add("room-1", "u1",
                new ExpenseRequest("u1", "카페", "FOOD", amount, null, null, null, null, null)));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    void add_customSharesMismatch_badRequest() {
        when(access.requireMember("room-1", "u1", true)).thenReturn(room);
        when(expenseMapper.countExpenses("room-1")).thenReturn(0);
        when(roomMapper.listMembers("room-1")).thenReturn(members);

        ApiException ex = assertThrows(ApiException.class, () -> service.add("room-1", "u1",
                new ExpenseRequest("u1", "숙소", "LODGING", 90_000, null, null, null, Map.of("u1", 40_000, "u2", 40_000), null)));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    void summary_computesMinimalSettlementTransfers() {
        when(access.requireMember("room-1", "u1")).thenReturn(room);
        when(roomMapper.listMembers("room-1")).thenReturn(members);

        // 민수가 숙소 90,000원 결제(3인 30,000원씩), 지영이 식비 30,000원 결제(3인 10,000원씩)
        // 결과: 민수 +50,000 / 지영 -10,000 / 현우 -40,000 → 현우→민수 40,000, 지영→민수 10,000
        RoomExpense e1 = new RoomExpense();
        e1.setExpenseId(1);
        e1.setRoomId("room-1");
        e1.setPayerId("u1");
        e1.setPayerName("민수");
        e1.setTitle("숙소");
        e1.setAmount(90_000);

        RoomExpense e2 = new RoomExpense();
        e2.setExpenseId(2);
        e2.setRoomId("room-1");
        e2.setPayerId("u2");
        e2.setPayerName("지영");
        e2.setTitle("저녁");
        e2.setAmount(30_000);

        when(expenseMapper.listExpenses("room-1")).thenReturn(List.of(e1, e2));
        when(expenseMapper.listSharesByRoom("room-1")).thenReturn(List.of(
                new RoomExpenseShare(1, "u1", "민수", 30_000),
                new RoomExpenseShare(1, "u2", "지영", 30_000),
                new RoomExpenseShare(1, "u3", "현우", 30_000),
                new RoomExpenseShare(2, "u1", "민수", 10_000),
                new RoomExpenseShare(2, "u2", "지영", 10_000),
                new RoomExpenseShare(2, "u3", "현우", 10_000)));

        RoomExpenseSummary summary = service.summary("room-1", "u1");
        assertEquals(120_000, summary.totalAmount());
        assertEquals(40_000, summary.perPersonAvg());
        assertEquals(200_000, summary.budgetPerPerson());
        assertEquals(2, summary.transfers().size());

        assertEquals("u3", summary.transfers().get(0).fromUserId());
        assertEquals("u1", summary.transfers().get(0).toUserId());
        assertEquals(40_000, summary.transfers().get(0).amount());

        assertEquals("u2", summary.transfers().get(1).fromUserId());
        assertEquals("u1", summary.transfers().get(1).toUserId());
        assertEquals(10_000, summary.transfers().get(1).amount());
    }

    @Test
    void remove_expenseFromOtherRoom_forbidden() {
        when(access.requireMember("room-1", "u1", true)).thenReturn(room);
        RoomExpense other = new RoomExpense();
        other.setExpenseId(99);
        other.setRoomId("room-other");
        when(expenseMapper.findExpense(99)).thenReturn(other);

        ApiException ex = assertThrows(ApiException.class, () -> service.remove("room-1", "u1", 99));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertTrue(ex.getMessage().contains("들어갈 수 없는 방"));
    }

    @Test
    void remove_byOtherMember_forbidden_butPayerAndManagerAllowed() {
        room.setOwnerId("owner");
        RoomExpense exp = new RoomExpense();
        exp.setExpenseId(7);
        exp.setRoomId("room-1");
        exp.setCreatedBy("u1");
        exp.setPayerId("u2");
        when(expenseMapper.findExpense(7)).thenReturn(exp);
        when(access.requireMember("room-1", "u3", true)).thenReturn(room);
        RoomMember plain = member("u3", "현우");
        plain.setRole("MEMBER");
        when(roomMapper.findMember("room-1", "u3")).thenReturn(plain);

        ApiException ex = assertThrows(ApiException.class, () -> service.remove("room-1", "u3", 7));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());

        when(access.requireMember("room-1", "u2", true)).thenReturn(room);
        service.remove("room-1", "u2", 7);

        plain.setRole("MANAGER");
        service.remove("room-1", "u3", 7);
        verify(expenseMapper, org.mockito.Mockito.times(2)).deleteExpense(7);
    }

    @Test
    void add_receiptPathOutsideReceiptFolder_badRequest() {
        when(access.requireMember("room-1", "u1", true)).thenReturn(room);
        when(expenseMapper.countExpenses("room-1")).thenReturn(0);
        when(roomMapper.listMembers("room-1")).thenReturn(members);

        for (String bad : new String[] { "/uploads/hotplaces/2026/12/a.jpg", "/uploads/receipts/../x.jpg",
                "/uploads/receipts/room-2/a.jpg", "/uploads/receipts/2026/12/a.jpg", "https://example.test/a.jpg" }) {
            ApiException ex = assertThrows(ApiException.class, () -> service.add("room-1", "u1",
                    new ExpenseRequest("u1", "식비", "FOOD", 10_000, null, null, null, null, bad)));
            assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        }
    }

    @Test
    void add_validReceiptPath_isStored() {
        when(access.requireMember("room-1", "u1", true)).thenReturn(room);
        when(expenseMapper.countExpenses("room-1")).thenReturn(0);
        when(roomMapper.listMembers("room-1")).thenReturn(members);
        doAnswer(inv -> {
            ((RoomExpense) inv.getArgument(0)).setExpenseId(11);
            return 1;
        }).when(expenseMapper).insertExpense(any(RoomExpense.class));
        RoomExpense stored = new RoomExpense();
        stored.setExpenseId(11);
        when(expenseMapper.findExpense(11)).thenReturn(stored);

        String path = "/uploads/receipts/room-1/a.jpg";
        when(fileStorage.receiptExists(path)).thenReturn(true);
        service.add("room-1", "u1", new ExpenseRequest("u1", "식비", "FOOD", 10_000, null, null, null, null, path));

        ArgumentCaptor<RoomExpense> captor = ArgumentCaptor.forClass(RoomExpense.class);
        verify(expenseMapper).insertExpense(captor.capture());
        assertEquals(path, captor.getValue().getReceiptPath());
    }

    @Test
    void remove_deletesReceiptFile() {
        RoomExpense exp = new RoomExpense();
        exp.setExpenseId(8);
        exp.setRoomId("room-1");
        exp.setCreatedBy("u1");
        exp.setReceiptPath("/uploads/receipts/2026/12/b.jpg");
        when(expenseMapper.findExpense(8)).thenReturn(exp);
        when(access.requireMember("room-1", "u1", true)).thenReturn(room);

        service.remove("room-1", "u1", 8);
        verify(receiptFiles).deleteUnused("room-1", "/uploads/receipts/2026/12/b.jpg");
    }

    @Test
    void update_replaceOrClearReceipt_deletesOldFile_andNullKeepsIt() {
        RoomExpense exp = new RoomExpense();
        exp.setExpenseId(9);
        exp.setRoomId("room-1");
        exp.setCreatedBy("u1");
        exp.setPayerId("u1");
        exp.setReceiptPath("/uploads/receipts/2026/12/old.jpg");
        when(expenseMapper.findExpense(9)).thenReturn(exp);
        when(access.requireMember("room-1", "u1", true)).thenReturn(room);
        when(roomMapper.listMembers("room-1")).thenReturn(members);

        // null = 그대로 둔다
        service.update("room-1", "u1", 9, new ExpenseRequest("u1", "식비", "FOOD", 10_000, null, null, null, null, null));
        assertEquals("/uploads/receipts/2026/12/old.jpg", exp.getReceiptPath());
        verify(receiptFiles, org.mockito.Mockito.never()).deleteUnused(any(), any());

        // 빈 문자열 = 빼기
        service.update("room-1", "u1", 9, new ExpenseRequest("u1", "식비", "FOOD", 10_000, null, null, null, null, ""));
        assertEquals(null, exp.getReceiptPath());
        verify(receiptFiles).deleteUnused("room-1", "/uploads/receipts/2026/12/old.jpg");
    }
}
