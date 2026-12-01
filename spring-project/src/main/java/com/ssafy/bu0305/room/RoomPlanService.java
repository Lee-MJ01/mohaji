package com.ssafy.bu0305.room;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** 날짜 맞추기(후보 기간·가능한 날·여행 날짜)와 1인 예산. 반환값은 이벤트 payload 와 같은 새 상태 */
public interface RoomPlanService {

    /** 방장. 시작 ≥ 오늘, 1~92일 */
    Map<String, Object> setDateWindow(String roomId, String userId, LocalDate start, LocalDate end);

    /** 멤버. 후보 기간 안의 날짜로 내 가능한 날을 통째로 바꾼다 */
    Map<String, Object> setMyDates(String roomId, String userId, List<LocalDate> days);

    /** 방장. start·end 가 모두 null 이면 여행 날짜 해제 */
    Map<String, Object> setTripDates(String roomId, String userId, LocalDate start, LocalDate end);

    /** 멤버 누구나. null=미정, 0~10,000,000 */
    Map<String, Object> setBudget(String roomId, String userId, Integer budgetPerPerson);
}
