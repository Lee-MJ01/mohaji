package com.ssafy.bu0305.ai.resource.dto;

import java.util.List;

/**
 * 이동 시간 도구 결과. from·to 는 실제로 계산에 쓴 지점, routes 는 문 앞에서 문 앞까지, rides 는 도시 사이 열차·버스·비행기 시간표.
 * 이름이 겹치면 found=false 와 candidates. 경로선 좌표는 크기 때문에 담지 않는다
 */
public record TravelTimeInfo(boolean found, String from, String to, List<Route> routes, List<Ride> rides,
        List<String> notes, List<String> candidates) {

    /** source : 실제 길찾기 값인지 어림값인지. 요금은 원, 모르면 null */
    public record Route(String mode, boolean estimated, String source, int minutes, String time, double km,
            Integer tollFee, Integer taxiFee, Integer transitFee, Integer transfers, Integer walkMinutes,
            List<String> steps) {
    }

    /** 가장 빠른 편(fastest)과 보통 걸리는 시간(usual), 그날 운행 편수. 역·터미널·공항까지 가는 시간은 빠져 있다 */
    public record Ride(String mode, String from, String to, String grade, int fastestMinutes, String fastest,
            String usual, Integer fare, int runsPerDay) {
    }

    /** 계산하지 못했을 때 : 이유와 (이름이 겹치면) 후보 */
    public static TravelTimeInfo none(List<String> notes, List<String> candidates) {
        return new TravelTimeInfo(false, null, null, List.of(), List.of(), notes, candidates);
    }
}
