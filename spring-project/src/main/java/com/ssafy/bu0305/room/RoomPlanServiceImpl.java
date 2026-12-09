package com.ssafy.bu0305.room;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.room.dto.RoomAvailability;
import com.ssafy.bu0305.room.dto.RoomMember;
import com.ssafy.bu0305.room.dto.TripRoom;
import com.ssafy.bu0305.room.event.RoomEvent.Actor;
import com.ssafy.bu0305.room.event.RoomEventPublisher;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class RoomPlanServiceImpl implements RoomPlanService {

    static final int MAX_WINDOW_DAYS = 92;
    static final int MAX_TRIP_DAYS = 10;
    static final int MAX_BUDGET = 10_000_000;

    private final TripRoomMapper mapper;
    private final RoomAccess access;
    private final RoomEventPublisher publisher;
    private final RoomChatService chat;
    private final Clock clock;

    @Override
    public Map<String, Object> setDateWindow(String roomId, String userId, LocalDate start, LocalDate end) {
        TripRoom room = access.requireManager(roomId, userId, true);
        access.requirePlanning(room);
        if (start == null || end == null) {
            throw ApiException.badRequest("날짜 범위의 시작일과 종료일을 모두 골라 주세요.");
        }
        if (start.isBefore(LocalDate.now(clock))) {
            throw ApiException.badRequest("오늘 이전 날짜는 고를 수 없어요.");
        }
        long days = ChronoUnit.DAYS.between(start, end) + 1;
        if (days < 1 || days > MAX_WINDOW_DAYS) {
            throw ApiException.badRequest("날짜 범위는 1~92일로 정해 주세요.");
        }

        // 여행 날짜가 새 기간 밖으로 나가면 해제한다
        boolean clearTrip = room.getTripStart() != null
                && (room.getTripStart().isBefore(start) || room.getTripEnd().isAfter(end));
        TripRoom change = new TripRoom();
        change.setRoomId(roomId);
        change.setDateWindowStart(start);
        change.setDateWindowEnd(end);
        mapper.updateRoom(change, true, clearTrip, false);
        mapper.deleteAvailabilityOutside(roomId, start, end);
        mapper.touchActivity(roomId);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("start", start);
        payload.put("end", end);
        payload.put("availability", availability(roomId));
        payload.put("tripStart", clearTrip ? null : room.getTripStart());
        payload.put("tripEnd", clearTrip ? null : room.getTripEnd());
        publisher.publish("DATE_WINDOW_SET", roomId, actor(roomId, userId), payload);
        return payload;
    }

    @Override
    public Map<String, Object> setMyDates(String roomId, String userId, List<LocalDate> days) {
        TripRoom room = access.requireMember(roomId, userId, true);
        access.requirePlanning(room);
        if (room.getDateWindowStart() == null) {
            throw ApiException.badRequest("먼저 방장이 날짜 범위를 정해야 해요.");
        }
        if (days == null) {
            throw ApiException.badRequest("요청 값이 올바르지 않아요.");
        }
        TreeSet<LocalDate> sorted = new TreeSet<>();
        for (LocalDate d : days) {
            if (d == null || d.isBefore(room.getDateWindowStart()) || d.isAfter(room.getDateWindowEnd())) {
                throw ApiException.badRequest("날짜 범위 안의 날짜만 고를 수 있어요.");
            }
            sorted.add(d);
        }
        mapper.deleteAvailabilityByUser(roomId, userId);
        if (!sorted.isEmpty()) {
            mapper.insertAvailability(roomId, userId, new ArrayList<>(sorted));
        }
        mapper.touchActivity(roomId);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("userId", userId);
        payload.put("days", new ArrayList<>(sorted));
        publisher.publish("MY_DATES_UPDATED", roomId, actor(roomId, userId), payload);
        return payload;
    }

    @Override
    public Map<String, Object> setTripDates(String roomId, String userId, LocalDate start, LocalDate end) {
        TripRoom room = access.requireManager(roomId, userId, true);
        access.requirePlanning(room);
        boolean clear = start == null && end == null;
        if (!clear) {
            validateTripDates(room, start, end);
        }
        TripRoom change = new TripRoom();
        change.setRoomId(roomId);
        change.setTripStart(clear ? null : start);
        change.setTripEnd(clear ? null : end);
        mapper.updateRoom(change, false, true, false);
        mapper.alignProposalDates(roomId,clear ? room.getDateWindowStart() : start);
        mapper.touchActivity(roomId);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tripStart", change.getTripStart());
        payload.put("tripEnd", change.getTripEnd());
        publisher.publish("TRIP_DATES_SET", roomId, actor(roomId, userId), payload);
        chat.system(roomId, clear ? "여행 날짜를 다시 정하기로 했어요" : "여행 날짜를 " + tripText(start, end) + "로 정했어요");
        return payload;
    }

    @Override
    public Map<String, Object> setBudget(String roomId, String userId, Integer budgetPerPerson) {
        TripRoom room = access.requireManager(roomId, userId, true);
        access.requirePlanning(room);
        if (budgetPerPerson != null && (budgetPerPerson < 0 || budgetPerPerson > MAX_BUDGET)) {
            throw ApiException.badRequest("1인 예산은 0원부터 1,000만 원까지 정할 수 있어요.");
        }
        TripRoom change = new TripRoom();
        change.setRoomId(roomId);
        change.setBudgetPerPerson(budgetPerPerson);
        mapper.updateRoom(change, false, false, true);
        mapper.alignProposalBudgets(roomId, budgetPerPerson);
        mapper.touchActivity(roomId);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("budgetPerPerson", budgetPerPerson);
        Actor actor = actor(roomId, userId);
        publisher.publish("BUDGET_SET", roomId, actor, payload);
        chat.system(roomId, budgetPerPerson == null ? "1인 예산을 지웠어요 — " + actor.name()
                : "1인 예산을 " + won(budgetPerPerson) + "으로 바꿨어요 — " + actor.name());
        return payload;
    }

    // ======================= 내부 =======================

    private void validateTripDates(TripRoom room, LocalDate start, LocalDate end) {
        if (start == null || end == null) {
            throw ApiException.badRequest("여행 시작일과 종료일을 모두 골라 주세요.");
        }
        long days = ChronoUnit.DAYS.between(start, end) + 1;
        if (days < 1 || days > MAX_TRIP_DAYS) {
            throw ApiException.badRequest("여행 날짜는 1~10일로 정해 주세요.");
        }
        if (room.getDateWindowStart() != null) {
            if (start.isBefore(room.getDateWindowStart()) || end.isAfter(room.getDateWindowEnd())) {
                throw ApiException.badRequest("날짜 범위 안에서 골라 주세요.");
            }
        } else if (start.isBefore(LocalDate.now(clock))) {
            throw ApiException.badRequest("오늘 이전 날짜는 고를 수 없어요.");
        }
    }

    /** "12/20~12/22" (하루면 "12/20 하루") */
    private String tripText(LocalDate start, LocalDate end) {
        String s = start.getMonthValue() + "/" + start.getDayOfMonth();
        if (start.equals(end)) {
            return s + " 하루";
        }
        return s + "~" + end.getMonthValue() + "/" + end.getDayOfMonth();
    }

    /** 만 원 단위로 나누어떨어지면 "30만 원", 아니면 "12,500원" */
    static String won(int amount) {
        if (amount > 0 && amount % 10_000 == 0) {
            return String.format(Locale.KOREA, "%,d만 원", amount / 10_000);
        }
        return String.format(Locale.KOREA, "%,d원", amount);
    }

    private Map<String, List<LocalDate>> availability(String roomId) {
        Map<String, List<LocalDate>> result = new LinkedHashMap<>();
        for (RoomAvailability a : mapper.listAvailability(roomId)) {
            result.computeIfAbsent(a.getUserId(), k -> new ArrayList<>()).add(a.getDay());
        }
        return result;
    }

    private Actor actor(String roomId, String userId) {
        RoomMember m = mapper.findMember(roomId, userId);
        return new Actor(m.getUserId(), m.getUserName());
    }
}
