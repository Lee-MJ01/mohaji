package com.ssafy.bu0305.room;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.service.FileStorageService;
import com.ssafy.bu0305.room.dto.ExpenseRequest;
import com.ssafy.bu0305.room.dto.RoomExpense;
import com.ssafy.bu0305.room.dto.RoomExpenseShare;
import com.ssafy.bu0305.room.dto.RoomExpenseSummary;
import com.ssafy.bu0305.room.dto.RoomExpenseSummary.MemberBalance;
import com.ssafy.bu0305.room.dto.RoomExpenseSummary.SettlementTransfer;
import com.ssafy.bu0305.room.dto.RoomMember;
import com.ssafy.bu0305.room.dto.TripRoom;
import com.ssafy.bu0305.room.event.RoomEvent.Actor;
import com.ssafy.bu0305.room.event.RoomEventPublisher;

import lombok.RequiredArgsConstructor;

/** 여행방 지출 기록 및 최소 송금 N분의 1 정산 (F2) */
@Service
@RequiredArgsConstructor
@Transactional
public class RoomExpenseServiceImpl implements RoomExpenseService {

    static final int MAX_EXPENSES = 200;
    static final int MAX_TITLE = 80;
    static final int MAX_MEMO = 150;
    static final int MAX_AMOUNT = 100_000_000;
    static final String RECEIPT_PREFIX = "/uploads/receipts/";
    private static final Set<String> CATEGORIES = Set.of("LODGING", "FOOD", "TRANSPORT", "ACTIVITY", "ETC");

    private final RoomExpenseMapper expenseMapper;
    private final TripRoomMapper roomMapper;
    private final RoomAccess access;
    private final RoomEventPublisher publisher;
    private final FileStorageService fileStorage;

    @Override
    @Transactional(readOnly = true)
    public RoomExpenseSummary summary(String roomId, String userId) {
        TripRoom room = access.requireMember(roomId, userId);
        List<RoomMember> members = roomMapper.listMembers(roomId);
        List<RoomExpense> expenses = expenseMapper.listExpenses(roomId);
        List<RoomExpenseShare> allShares = expenseMapper.listSharesByRoom(roomId);

        Map<Integer, List<RoomExpenseShare>> byExpense = new LinkedHashMap<>();
        for (RoomExpenseShare share : allShares) {
            byExpense.computeIfAbsent(share.getExpenseId(), k -> new ArrayList<>()).add(share);
        }
        long totalAmount = 0L;
        for (RoomExpense exp : expenses) {
            exp.setShares(byExpense.getOrDefault(exp.getExpenseId(), List.of()));
            totalAmount += exp.getAmount();
        }
        return buildSummary(room, members, expenses, totalAmount);
    }

    @Override
    public RoomExpense add(String roomId, String userId, ExpenseRequest request) {
        access.requireMember(roomId, userId, true);
        if (expenseMapper.countExpenses(roomId) >= MAX_EXPENSES) {
            throw ApiException.conflict("지출 기록은 방마다 " + MAX_EXPENSES + "건까지 남길 수 있어요.");
        }
        List<RoomMember> members = roomMapper.listMembers(roomId);
        ValidatedExpense v = validate(request, userId, members);

        RoomExpense exp = new RoomExpense();
        exp.setRoomId(roomId);
        exp.setPayerId(v.payer.getUserId());
        exp.setPayerName(v.payer.getUserName());
        exp.setTitle(v.title);
        exp.setCategory(v.category);
        exp.setAmount(v.amount);
        exp.setSpentDate(request.spentDate());
        exp.setMemo(v.memo);
        exp.setReceiptPath(v.receiptPath);
        exp.setCreatedBy(userId);
        expenseMapper.insertExpense(exp);
        expenseMapper.insertShares(exp.getExpenseId(), v.shares);
        roomMapper.touchActivity(roomId);

        RoomExpense saved = loadExpense(exp.getExpenseId());
        publisher.publish("EXPENSE_CHANGED", roomId, actor(roomId, userId), Map.of("expenseId", saved.getExpenseId()));
        return saved;
    }

    @Override
    public RoomExpense update(String roomId, String userId, int expenseId, ExpenseRequest request) {
        TripRoom room = access.requireMember(roomId, userId, true);
        RoomExpense existing = requireInRoom(roomId, expenseId);
        requireEditor(room, roomId, userId, existing);
        List<RoomMember> members = roomMapper.listMembers(roomId);
        ValidatedExpense v = validate(request, existing.getPayerId() != null ? existing.getPayerId() : userId, members);

        existing.setPayerId(v.payer.getUserId());
        existing.setPayerName(v.payer.getUserName());
        existing.setTitle(v.title);
        existing.setCategory(v.category);
        existing.setAmount(v.amount);
        existing.setSpentDate(request.spentDate());
        existing.setMemo(v.memo);
        // receiptPath: null = 그대로, 빈 문자열 = 영수증 빼기, 값 = 교체
        String oldReceipt = existing.getReceiptPath();
        if (request.receiptPath() != null) {
            existing.setReceiptPath(v.receiptPath);
        }
        expenseMapper.updateExpense(existing);
        if (request.receiptPath() != null && oldReceipt != null && !oldReceipt.equals(v.receiptPath)) {
            fileStorage.delete(oldReceipt);
        }
        expenseMapper.deleteShares(expenseId);
        expenseMapper.insertShares(expenseId, v.shares);
        roomMapper.touchActivity(roomId);

        RoomExpense saved = loadExpense(expenseId);
        publisher.publish("EXPENSE_CHANGED", roomId, actor(roomId, userId), Map.of("expenseId", expenseId));
        return saved;
    }

    @Override
    public void remove(String roomId, String userId, int expenseId) {
        TripRoom room = access.requireMember(roomId, userId);
        RoomExpense existing = requireInRoom(roomId, expenseId);
        requireEditor(room, roomId, userId, existing);
        expenseMapper.deleteExpense(expenseId);
        fileStorage.delete(existing.getReceiptPath());
        roomMapper.touchActivity(roomId);
        publisher.publish("EXPENSE_CHANGED", roomId, actor(roomId, userId), Map.of("expenseId", expenseId));
    }

    // ======================= 정산 계산 =======================

    static RoomExpenseSummary buildSummary(TripRoom room, List<RoomMember> members, List<RoomExpense> expenses, long totalAmount) {
        Map<String, String> names = new LinkedHashMap<>();
        Map<String, Long> paidMap = new LinkedHashMap<>();
        Map<String, Long> shareMap = new LinkedHashMap<>();
        for (RoomMember m : members) {
            names.put(m.getUserId(), m.getUserName());
            paidMap.put(m.getUserId(), 0L);
            shareMap.put(m.getUserId(), 0L);
        }
        for (RoomExpense e : expenses) {
            if (e.getPayerId() != null) {
                names.putIfAbsent(e.getPayerId(), e.getPayerName() != null ? e.getPayerName() : "탈퇴한 회원");
                paidMap.merge(e.getPayerId(), (long) e.getAmount(), Long::sum);
            }
            for (RoomExpenseShare s : e.getShares()) {
                names.putIfAbsent(s.getUserId(), s.getUserName() != null ? s.getUserName() : "탈퇴한 회원");
                shareMap.merge(s.getUserId(), (long) s.getShareAmount(), Long::sum);
            }
        }

        List<MemberBalance> balances = new ArrayList<>();
        List<LedgerEntry> creditors = new ArrayList<>();
        List<LedgerEntry> debtors = new ArrayList<>();
        for (Map.Entry<String, String> entry : names.entrySet()) {
            String uid = entry.getKey();
            String uname = entry.getValue();
            long paid = paidMap.getOrDefault(uid, 0L);
            long share = shareMap.getOrDefault(uid, 0L);
            long bal = paid - share;
            balances.add(new MemberBalance(uid, uname, paid, share, bal));
            if (bal > 0) {
                creditors.add(new LedgerEntry(uid, uname, bal));
            } else if (bal < 0) {
                debtors.add(new LedgerEntry(uid, uname, -bal));
            }
        }

        // 큰 금액부터 매칭해 송금 횟수를 최소화한다
        creditors.sort(Comparator.comparingLong((LedgerEntry x) -> x.amount).reversed().thenComparing(x -> x.userId));
        debtors.sort(Comparator.comparingLong((LedgerEntry x) -> x.amount).reversed().thenComparing(x -> x.userId));

        List<SettlementTransfer> transfers = new ArrayList<>();
        int ci = 0;
        int di = 0;
        while (di < debtors.size() && ci < creditors.size()) {
            LedgerEntry d = debtors.get(di);
            LedgerEntry c = creditors.get(ci);
            long send = Math.min(d.amount, c.amount);
            if (send > 0) {
                transfers.add(new SettlementTransfer(d.userId, d.userName, c.userId, c.userName, send));
                d.amount -= send;
                c.amount -= send;
            }
            if (d.amount == 0) di++;
            if (c.amount == 0) ci++;
        }

        int memberCount = Math.max(1, members.size());
        long perPersonAvg = totalAmount == 0 ? 0 : Math.round((double) totalAmount / memberCount);
        return new RoomExpenseSummary(totalAmount, expenses.size(), perPersonAvg, room.getBudgetPerPerson(),
                expenses, balances, transfers);
    }

    // ======================= 검증·분배 =======================

    private ValidatedExpense validate(ExpenseRequest req, String defaultPayerId, List<RoomMember> members) {
        if (req == null) {
            throw ApiException.badRequest("지출 내용을 입력해 주세요.");
        }
        String title = req.title() == null ? "" : req.title().trim();
        if (title.isEmpty() || title.length() > MAX_TITLE) {
            throw ApiException.badRequest("지출 항목은 1~80자로 써 주세요.");
        }
        if (req.amount() == null || req.amount() < 1 || req.amount() > MAX_AMOUNT) {
            throw ApiException.badRequest("금액은 1원 이상 1억 원 이하로 입력해 주세요.");
        }
        int amount = req.amount();

        String category = req.category() == null || req.category().isBlank()
                ? "ETC" : req.category().trim().toUpperCase(Locale.ROOT);
        if (!CATEGORIES.contains(category)) {
            throw ApiException.badRequest("지출 분류를 다시 골라 주세요.");
        }
        String memo = req.memo() == null || req.memo().isBlank() ? null : req.memo().trim();
        if (memo != null && memo.length() > MAX_MEMO) {
            throw ApiException.badRequest("메모는 150자까지 쓸 수 있어요.");
        }

        Map<String, RoomMember> byId = new LinkedHashMap<>();
        for (RoomMember m : members) {
            byId.put(m.getUserId(), m);
        }
        String payerId = req.payerId() == null || req.payerId().isBlank() ? defaultPayerId : req.payerId().trim();
        RoomMember payer = byId.get(payerId);
        if (payer == null) {
            throw ApiException.badRequest("결제한 사람은 방 멤버 중에서 골라 주세요.");
        }

        String receiptPath = validateReceiptPath(req.receiptPath());

        List<RoomExpenseShare> shares = buildShares(amount, req.participantIds(), req.shares(), byId, members);
        return new ValidatedExpense(payer, title, category, amount, memo, receiptPath, shares);
    }

    /** 영수증 경로는 이 서비스가 저장한 영수증 폴더 안의 값만 받는다 (남의 파일 경로 주입 방지). 비어 있으면 null */
    static String validateReceiptPath(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        String p = path.trim();
        if (!p.startsWith(RECEIPT_PREFIX) || p.length() > 255 || p.contains("..") || p.contains("\\")) {
            throw ApiException.badRequest("영수증 사진을 다시 올려 주세요.");
        }
        return p;
    }

    private List<RoomExpenseShare> buildShares(int amount, List<String> participantIds,
            Map<String, Integer> customShares, Map<String, RoomMember> byId, List<RoomMember> allMembers) {
        List<RoomExpenseShare> out = new ArrayList<>();
        if (customShares != null && !customShares.isEmpty()) {
            long sum = 0L;
            for (Map.Entry<String, Integer> e : customShares.entrySet()) {
                RoomMember m = byId.get(e.getKey());
                if (m == null) {
                    throw ApiException.badRequest("방 멤버만 정산에 넣을 수 있어요.");
                }
                int val = e.getValue() == null ? 0 : e.getValue();
                if (val < 0) {
                    throw ApiException.badRequest("멤버별 몫은 0원 이상이어야 해요.");
                }
                if (val > 0) {
                    out.add(new RoomExpenseShare(null, m.getUserId(), m.getUserName(), val));
                    sum += val;
                }
            }
            if (out.isEmpty()) {
                throw ApiException.badRequest("함께 나눌 멤버를 한 명 이상 골라 주세요.");
            }
            if (sum != amount) {
                throw ApiException.badRequest("멤버별 몫의 합계가 전체 금액과 같아야 해요.");
            }
            return out;
        }

        Set<String> targetIds = new LinkedHashSet<>();
        if (participantIds == null || participantIds.isEmpty()) {
            for (RoomMember m : allMembers) {
                targetIds.add(m.getUserId());
            }
        } else {
            for (String pid : participantIds) {
                if (pid == null || pid.isBlank()) continue;
                String clean = pid.trim();
                if (!byId.containsKey(clean)) {
                    throw ApiException.badRequest("방 멤버만 정산에 넣을 수 있어요.");
                }
                targetIds.add(clean);
            }
        }
        if (targetIds.isEmpty()) {
            throw ApiException.badRequest("함께 나눌 멤버를 한 명 이상 골라 주세요.");
        }
        int n = targetIds.size();
        int base = amount / n;
        int rem = amount % n;
        int idx = 0;
        for (String uid : targetIds) {
            RoomMember m = byId.get(uid);
            int share = base + (idx < rem ? 1 : 0);
            out.add(new RoomExpenseShare(null, uid, m.getUserName(), share));
            idx++;
        }
        return out;
    }

    /** 돈 기록이라 기록한 사람·결제한 사람·방장(공동 방장 포함)만 고치거나 지운다 */
    private void requireEditor(TripRoom room, String roomId, String userId, RoomExpense expense) {
        if (userId.equals(expense.getCreatedBy()) || userId.equals(expense.getPayerId())
                || userId.equals(room.getOwnerId())) {
            return;
        }
        RoomMember me = roomMapper.findMember(roomId, userId);
        if (me != null && ("OWNER".equals(me.getRole()) || "MANAGER".equals(me.getRole()))) {
            return;
        }
        throw ApiException.forbidden("지출을 기록했거나 결제한 사람, 방장만 고칠 수 있어요.");
    }

    private RoomExpense requireInRoom(String roomId, int expenseId) {
        RoomExpense exp = expenseMapper.findExpense(expenseId);
        if (exp == null || !roomId.equals(exp.getRoomId())) {
            throw ApiException.forbidden(RoomAccess.NOT_ALLOWED);
        }
        return exp;
    }

    private RoomExpense loadExpense(int expenseId) {
        RoomExpense exp = expenseMapper.findExpense(expenseId);
        if (exp != null) {
            exp.setShares(expenseMapper.listSharesByExpense(expenseId));
        }
        return exp;
    }

    private Actor actor(String roomId, String userId) {
        RoomMember m = roomMapper.findMember(roomId, userId);
        return m == null ? null : new Actor(m.getUserId(), m.getUserName());
    }

    private record ValidatedExpense(RoomMember payer, String title, String category, int amount, String memo,
            String receiptPath, List<RoomExpenseShare> shares) {
    }

    private static final class LedgerEntry {
        final String userId;
        final String userName;
        long amount;

        LedgerEntry(String userId, String userName, long amount) {
            this.userId = userId;
            this.userName = userName;
            this.amount = amount;
        }
    }
}
