package com.ssafy.bu0305.ai.tool;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.resource.dto.ParkingInfo;
import com.ssafy.bu0305.ai.resource.dto.ParkingInfo.Lot;
import com.ssafy.bu0305.ai.tool.PlaceFinder.Found;
import com.ssafy.bu0305.ai.tool.PlaceFinder.Spot;
import com.ssafy.bu0305.external.KakaoLocalClient.NearPlace;
import com.ssafy.bu0305.model.dto.ParkingDtos.ParkingLot;
import com.ssafy.bu0305.model.dto.ParkingDtos.ParkingResponse;
import com.ssafy.bu0305.model.service.ParkingFeeIndex;
import com.ssafy.bu0305.model.service.ParkingService;
import com.ssafy.bu0305.util.GeoUtil;

import lombok.RequiredArgsConstructor;

/** 주차장 Tool : 장소 반경 500m(없으면 1.5km) 의 주차장과 예상 요금 (조회는 기존 ParkingService) */
@Component
@RequiredArgsConstructor
public class ParkingTool {

    static final int DEFAULT_STAY = 120;
    private static final int MAX_STAY = 1440;
    /** 500m 안에 없을 때 넓혀 찾는 거리 (성산일출봉은 봉우리에서 주차장까지 약 800m) */
    static final int FAR_METERS = 1500;
    private static final long PLACE_LIMIT_MS = 4500;
    private static final long TOTAL_LIMIT_MS = 9500;

    private final PlaceFinder places;
    private final ParkingService parkingService;
    private final ParkingFeeIndex feeIndex;

    @Tool(name = "findParking", description = "장소 이름으로 가까운 주차장(최대 5곳)과 예상 주차 요금을 조회한다. \"해운대 주차할 데 있나\", \"경복궁 주차비 얼마야\"처럼 주차를 물으면 쓴다. "
            + "빈자리는 알 수 없다. 답할 때 place(실제 기준 지점)와 notes 를 밝힌다. candidates 가 있으면 이름이 겹친 것이다 : 앞 대화로 분명하면 그 후보 이름으로 다시 조회하고, 아니면 어느 곳인지 묻는다.")
    public ParkingInfo findParking(
            @ToolParam(description = "장소 이름. 겹칠 수 있는 이름은 지역을 붙인다. 예: 해운대, 경복궁, 강릉 중앙시장") String place,
            @ToolParam(description = "머무는 시간(분). 말하지 않았으면 비운다(2시간으로 계산)", required = false) Integer stayMinutes,
            ToolContext ctx) {
        AiToolSupport.step(ctx, "주차장을 찾는 중이에요");
        int stay = stayMinutes == null || stayMinutes <= 0 ? DEFAULT_STAY : Math.min(stayMinutes, MAX_STAY);
        return AiToolSupport.trace(ctx).record("findParking", AiToolSupport.args("place", place, "stayMinutes", stay),
                () -> parking(place, stay),
                p -> p.found() ? p.place() + " 주변 " + p.lots().size() + "곳" : p.notes().getLast(),
                e -> ParkingInfo.none(stay, List.of("지금은 주차장을 조회하지 못했어요."), List.of()));
    }

    private ParkingInfo parking(String place, int stay) {
        long placeLimit = Parallel.deadline(PLACE_LIMIT_MS);
        long limit = Parallel.deadline(TOTAL_LIMIT_MS);
        Found found = Parallel.await(Parallel.start(() -> places.find(place)), placeLimit);
        if (found == null || found.spot() == null) {
            return ParkingInfo.none(stay, List.of(found == null ? PlaceFinder.UNAVAILABLE : found.message()),
                    found == null ? List.of() : found.candidates());
        }
        Spot spot = found.spot();
        List<String> notes = new ArrayList<>();
        if (spot.note() != null) {
            notes.add(spot.note() + (spot.area() ? " 가려는 장소 이름을 알면 그 근처로 찾을 수 있어요." : ""));
        }
        ParkingResponse r = Parallel.await(Parallel.start(() -> near(spot, stay)), limit);
        if (r == null || !r.live()) { // 조회 실패를 "주차장 없음"으로 말하지 않는다
            notes.add("지금은 주차장을 조회하지 못했어요.");
            return ParkingInfo.none(stay, notes, List.of());
        }
        boolean feeReady = feeIndex.ready();
        List<Lot> lots = r.items().stream().map(l -> lot(l, spot, stay, feeReady)).sorted(Comparator.comparingInt(Lot::distanceMeters)).toList();
        if (lots.isEmpty()) {
            notes.add("반경 " + FAR_METERS / 1000.0 + "km 안에서 주차장을 찾지 못했어요.");
        } else {
            if (lots.getFirst().distanceMeters() > 500) {
                notes.add("500m 안에는 없어 더 넓게 찾은 가장 가까운 주차장이에요.");
            }
            notes.add("거리는 직선거리이고 빈자리는 알 수 없어요. " + (feeReady ? "요금은 공공데이터로 계산한 예상 값이라 현장과 다를 수 있어요."
                    : "요금 자료를 아직 불러오지 못해 요금은 확인하지 못했어요. 잠시 뒤 다시 물으면 나올 수 있어요."));
        }
        return new ParkingInfo(true, spot.label(), stay, lots, notes, List.of());
    }

    /** 500m 안에 없으면 가장 가까운 주차장을 넓게 찾아 그 주변을 다시 본다 */
    private ParkingResponse near(Spot spot, int stay) {
        ParkingResponse r = parkingService.near(spot.lat(), spot.lng(), stay);
        if (!r.live() || !r.items().isEmpty()) {
            return r;
        }
        NearPlace far = places.nearestParking(spot, FAR_METERS);
        return far == null ? r : parkingService.near(far.lat(), far.lng(), stay);
    }

    /** 거리는 말한 장소에서 다시 잰다 (넓게 찾았으면 기준 좌표가 다르다) */
    private static Lot lot(ParkingLot l, Spot spot, int stay, boolean feeReady) {
        Integer fee = l.estimatedFee();
        String text = fee == null ? feeReady ? "요금 정보 없음" : "요금 확인 못 함" : fee == 0 ? "무료"
                : RouteTool.time(stay) + "에 약 " + String.format("%,d원", fee);
        return new Lot(l.name(), l.addr(), GeoUtil.meters(spot.lat(), spot.lng(), l.lat(), l.lng()), text);
    }
}
