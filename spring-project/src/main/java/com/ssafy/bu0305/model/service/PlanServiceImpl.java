package com.ssafy.bu0305.model.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.CustomPlace;
import com.ssafy.bu0305.model.dto.DayStarts;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PlaceJson;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.Plan;
import com.ssafy.bu0305.model.dto.PlanDetail;
import com.ssafy.bu0305.model.dto.PlanItem;
import com.ssafy.bu0305.model.dto.PlanRegion;
import com.ssafy.bu0305.model.dto.PlanRequest;
import com.ssafy.bu0305.model.dto.PlanShowcase;
import com.ssafy.bu0305.model.dto.PlanTransit;
import com.ssafy.bu0305.model.dto.RegionKey;
import com.ssafy.bu0305.model.dto.TravelMode;
import com.ssafy.bu0305.model.mapper.PlanItemMapper;
import com.ssafy.bu0305.model.mapper.PlanMapper;
import com.ssafy.bu0305.model.mapper.PlanRegionMapper;
import com.ssafy.bu0305.model.mapper.PlanTransitMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
// 조회는 트랜잭션을 열지 않는다 : DB 가 멀면 시작·종료 왕복이 조회보다 오래 걸린다
@Transactional(propagation = Propagation.SUPPORTS, readOnly = true)
public class PlanServiceImpl implements PlanService {

    static final int MAX_DAYS = 30;
    static final int MAX_ITEMS = 100;
    static final int MAX_REGIONS = 60;
    /** 고른 경로 JSON 상한 (경로선 200점 + 단계 정보가 들어가도 넉넉하게) */
    static final int MAX_CHOICE = 20000;
    static final int MAX_PLACE_NAME = 100;
    static final int MAX_PLACE_ADDR = 200;
    /** 관광지 숙박 유형 — 직접 고른 숙소도 같게 취급 (다음 날 출발 기준) */
    static final int HOTEL_TYPE = 32;
    private static final String PLAN_NOT_FOUND = "여행 계획을 찾을 수 없어요.";
    private static final int MAX_SIZE = 50;
    private static final int SHOWCASE_SIZE = 12;
    private static final String DEFAULT_MODE = TravelMode.TRANSIT.name();
    static final int MAX_COST = 100_000_000;

    private final PlanMapper planMapper;
    private final PlanItemMapper planItemMapper;
    private final PlanRegionMapper planRegionMapper;
    private final PlanTransitMapper planTransitMapper;
    private final PopularRegionService popularRegionService;
    private final AdminLogService adminLogService;

    @Override
    public List<Plan> mine(Member login) {
        return planMapper.selectMine(login.getUserId());
    }

    @Override
    public PageResponse<Plan> publicPlans(int page, int size, String sort) {
        int p = Math.max(page, 1);
        int s = Math.min(Math.max(size, 1), MAX_SIZE);
        int total = planMapper.countPublic();
        String order = "views".equals(sort) || "likes".equals(sort) ? sort : "latest";
        long offset = (p - 1L) * s;
        List<Plan> items = offset >= total ? List.of() : planMapper.selectPublic((int) offset, s, order);
        return new PageResponse<>(items, total, p, s);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LikeResult like(Member login, int planId) {
        lockLikingMember(login);
        Plan plan = lockPersonalPlan(planId);
        requirePublicPlan(plan);
        if (plan.getUserId().equals(login.getUserId())) {
            throw ApiException.badRequest("내 계획에는 좋아요를 누를 수 없어요.");
        }
        planMapper.insertLike(planId, login.getUserId());
        return refreshLikeCount(planId, true);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LikeResult unlike(Member login, int planId) {
        lockLikingMember(login);
        requirePublicPlan(lockPersonalPlan(planId));
        planMapper.deleteLike(planId, login.getUserId());
        return refreshLikeCount(planId, false);
    }

    private void lockLikingMember(Member login) {
        // 탈퇴와 좋아요 변경 순서를 맞추도록 회원 행부터 잠근다.
        if (planMapper.lockLikeMember(login.getUserId()) == null) {
            throw ApiException.unauthorized("다시 로그인해 주세요.");
        }
    }

    private static void requirePublicPlan(Plan plan) {
        if (!Boolean.TRUE.equals(plan.getIsPublic())) {
            throw ApiException.notFound(PLAN_NOT_FOUND);
        }
    }

    private LikeResult refreshLikeCount(int planId, boolean liked) {
        planMapper.updateLikeCount(planId);
        return new LikeResult(liked, planMapper.selectLikeCount(planId));
    }

    /** 계획 행부터 잠가 같은 계획의 좋아요 변경과 재집계가 차례로 진행되게 한다. */
    private Plan lockPersonalPlan(int planId) {
        Plan plan = planMapper.lockPlan(planId);
        if (plan == null) {
            throw ApiException.notFound(PLAN_NOT_FOUND);
        }
        return plan;
    }

    @Override
    public PlanShowcase showcase() {
        List<Plan> featured = planMapper.selectFeatured(SHOWCASE_SIZE);
        Set<Integer> featuredIds = featured.stream().map(Plan::getPlanId).collect(Collectors.toSet());
        // 추천에 이미 나온 계획은 뒤로 미룬다. 단, 좋아요 받은 계획이 그것뿐이면 비워 두지 않고 추천 계획도 보여 준다
        List<Plan> liked = planMapper.selectMostLiked(SHOWCASE_SIZE + featuredIds.size());
        List<Plan> ordered = new ArrayList<>(liked.stream().filter(plan -> !featuredIds.contains(plan.getPlanId())).toList());
        ordered.addAll(liked.stream().filter(plan -> featuredIds.contains(plan.getPlanId())).toList());
        List<PlanShowcase.Card> popular = ordered.stream()
                .limit(SHOWCASE_SIZE)
                .map(PlanShowcase.Card::of)
                .toList();
        return new PlanShowcase(featured.stream().map(PlanShowcase.Card::of).toList(), popular);
    }

    @Override
    public PageResponse<Plan> adminPlans(String keyword, int page, int size) {
        int p = Math.max(page, 1);
        int s = Math.min(Math.max(size, 1), MAX_SIZE);
        String term = keyword == null ? "" : keyword.strip();
        int total = planMapper.countAdminPlans(term);
        List<Plan> items = total == 0 ? List.of() : planMapper.selectAdminPlans(term, (long) (p - 1) * s, s);
        return new PageResponse<>(items, total, p, s);
    }

    @Override
    @Transactional
    public void setFeatured(Member admin, int planId, boolean featured, String note) {
        Plan plan = lockPersonalPlan(planId);
        if (!Boolean.TRUE.equals(plan.getIsPublic())) {
            throw ApiException.badRequest("공개된 계획만 추천할 수 있어요.");
        }
        String clean = featured && note != null ? note.strip() : null;
        if (clean != null && clean.codePointCount(0, clean.length()) > 100) {
            clean = clean.substring(0, clean.offsetByCodePoints(0, 100));
        }
        planMapper.updateFeatured(planId, featured, clean == null || clean.isEmpty() ? null : clean);
        adminLogService.record(admin, AdminLogService.PLAN_FEATURED, "PLAN", planId,
                featured ? "공개 계획 추천" : "공개 계획 추천 해제");
    }

    @Override
    public PlanDetail get(int planId, Member login) {
        requirePersonalPlan(planId);
        PlanDetail detail = readPlan(planId, login, false);
        if (login != null) {
            detail.getPlan().setLikedByMe(planMapper.existsLike(planId, login.getUserId()));
        }
        return detail;
    }

    @Override
    public PlanDetail getRoomPlan(int planId, Member login) {
        return readPlan(planId, login, true);
    }

    private PlanDetail readPlan(int planId, Member login, boolean roomPlan) {
        Plan plan = findPlan(planId);
        boolean owner = login != null && plan.getUserId().equals(login.getUserId());
        if (!owner) {
            requirePublicPlan(plan);
        }
        List<PlanItem> items = planItemMapper.selectByPlan(planId);
        List<PlanRegion> regions = PlanRegions.attach(planRegionMapper.selectByPlan(planId), items);
        List<PlanTransit> all = planTransitMapper.selectByPlan(planId);
        List<PlanTransit> transits = attachTransits(regions, all);
        PlanTransit back = returnTransitOf(all);
        if (!owner || roomPlan) {
            boolean hasPrivateCost = !owner || hasEndpoints(plan, back);
            transits = hideEndpoints(plan, transits, items);
            back = null;
            if (hasPrivateCost) {
                hidePrivateCost(plan, items, transits);
            }
        }
        if (!owner && !roomPlan) {
            hideCustomPlaceDetails(items, transits);
        }
        return new PlanDetail(plan, regions, items, transits, back, owner);
    }

    private static boolean hasEndpoints(Plan plan, PlanTransit back) {
        return plan.getOriginJson() != null || plan.getReturnToJson() != null
                || plan.getReturnLegChoice() != null || back != null;
    }

    /** 출발지·귀가지와 그 좌표가 들어간 경로를 가린다 */
    private static List<PlanTransit> hideEndpoints(Plan plan, List<PlanTransit> transits, List<PlanItem> items) {
        plan.setOriginJson(null);
        plan.setReturnToJson(null);
        plan.setReturnMode(null);
        plan.setReturnLegMode(null);
        plan.setReturnLegChoice(null);
        return withoutOriginLegs(transits, items);
    }

    /**
     * 출발지에서 오는 길 지우기 : 첫 블록으로 오는 교통편(출발역까지 가는 길에 출발지 좌표)과
     * 첫 장소의 고른 경로(출발지 → 첫 장소). items 는 첫 장소의 legChoice 만 비운다
     */
    static List<PlanTransit> withoutOriginLegs(List<PlanTransit> transits, List<PlanItem> items) {
        items.stream().findFirst()
                .ifPresent(it -> it.setLegChoice(null));
        return transits.stream().filter(t -> t.getToRegionIdx() == null || t.getToRegionIdx() != 0).toList();
    }

    /** 숙소 좌표는 앞뒤 장소나 역까지의 저장 경로에도 들어갈 수 있다 */
    private static void hideCustomPlaceDetails(List<PlanItem> items, List<PlanTransit> transits) {
        Map<Integer, PlanItem> first = new HashMap<>();
        Map<Integer, PlanItem> last = new HashMap<>();
        for (PlanItem item : items) {
            Integer region = item.getRegionIdx();
            first.putIfAbsent(region, item);
            if (isCustomHotel(last.put(region, item))) {
                item.setLegChoice(null);
            }
            CustomPlace place = item.getPlace();
            if (place != null) {
                place.setAddr(null);
                place.setKakaoId(null);
                if (isCustomHotel(item)) {
                    place.setKind(CustomPlace.HOTEL);
                    place.setName("숙소");
                    place.setLat(null);
                    place.setLng(null);
                    item.setTitle(place.getName());
                    item.setLatitude(null);
                    item.setLongitude(null);
                    item.setLegChoice(null);
                }
            }
        }
        for (PlanTransit transit : transits) {
            int to = transit.getToRegionIdx();
            if (isCustomHotel(last.get(to - 1))) {
                transit.setInChoice(null);
            }
            if (isCustomHotel(first.get(to))) {
                transit.setOutChoice(null);
            }
        }
    }

    private static boolean isCustomHotel(PlanItem item) {
        return item != null && item.getPlace() != null
                && (CustomPlace.HOTEL.equals(item.getPlace().getKind())
                        || Integer.valueOf(HOTEL_TYPE).equals(item.getContentTypeId()));
    }

    /**
     * 남의 계획 경비 : 출발지·귀가지 구간 요금을 뺀 값만 보인다 (목록의 PlanMapper.xml publicCost 와 같은 값).
     * transits 는 이미 withoutOriginLegs 를 거친 목록 (귀가 교통편 제외)
     */
    static void hidePrivateCost(Plan plan, List<PlanItem> items, List<PlanTransit> transits) {
        plan.setMoveFare(plan.getMoveFarePublic());
        plan.setMoveFarePublic(null);
        long total = items.stream().mapToLong(it -> it.getCost() == null ? 0 : it.getCost()).sum()
                + transits.stream().mapToLong(t -> t.getFare() == null ? 0 : t.getFare()).sum()
                + (plan.getMoveFare() == null ? 0 : plan.getMoveFare())
                + (plan.getParkingCost() == null ? 0 : plan.getParkingCost());
        plan.setTotalCost((int) Math.min(Integer.MAX_VALUE, total));
    }

    /** 귀가 교통편 = 도착 블록이 없는 행 (18_plan_endpoints.sql) */
    static PlanTransit returnTransitOf(List<PlanTransit> all) {
        return all.stream().filter(t -> t.getToRegionId() == null).findFirst().orElse(null);
    }

    @Override
    @Transactional
    public int create(Member login, PlanRequest req) {
        validate(req);
        Plan plan = toPlan(req);
        plan.setUserId(login.getUserId());
        planMapper.insert(plan);
        saveAll(plan.getPlanId(), req.getRegions(), req.getItems(), req.getTransits(), req.getReturnTransit());
        Set<Integer> recorded = new HashSet<>();
        for (PlanRegion region : req.getRegions()) {
            if (recorded.add(region.getSidoCode())) {
                popularRegionService.record(region.getSidoCode(), region.getGugunCode(), PopularRegionService.PLAN, null);
            }
        }
        return plan.getPlanId();
    }

    @Override
    @Transactional
    public void update(Member login, int planId, PlanRequest req) {
        requireOwner(lockPersonalPlan(planId), login);
        saveUpdate(planId, req);
    }

    @Override
    @Transactional
    public void updateRoomPlan(Member login, int planId, PlanRequest req) {
        findOwned(planId, login);
        saveUpdate(planId, req);
    }

    private void saveUpdate(int planId, PlanRequest req) {
        validate(req);
        Plan plan = toPlan(req);
        plan.setPlanId(planId);
        planMapper.update(plan);
        replaceAll(planId, req.getRegions(), req.getItems(), req.getTransits(), req.getReturnTransit());
    }

    @Override
    @Transactional
    public void remove(Member login, int planId) {
        requirePersonalPlan(planId);
        findOwned(planId, login);
        planMapper.delete(planId); // 항목은 ON DELETE CASCADE
    }

    @Override
    @Transactional
    public void addItem(Member login, int planId, int attractionNo) {
        requireOwner(lockPersonalPlan(planId), login);
        Plan plan = findPlan(planId);
        List<Attraction> found = planItemMapper.selectAreas(Set.of(attractionNo));
        if (found.size() != 1) {
            throw ApiException.badRequest("없는 관광지예요.");
        }
        int lastDay = (int) ChronoUnit.DAYS.between(plan.getStartDate(), plan.getEndDate()) + 1;
        if (planItemMapper.existsInDay(planId, lastDay, attractionNo) > 0) {
            throw ApiException.conflict("이미 담긴 장소예요.");
        }
        List<PlanItem> items = new ArrayList<>(planItemMapper.selectByPlan(planId));
        List<PlanRegion> regions = new ArrayList<>(PlanRegions.attach(planRegionMapper.selectByPlan(planId), items));
        List<PlanTransit> all = planTransitMapper.selectByPlan(planId);
        List<PlanTransit> transits = attachTransits(regions, all);

        // 마지막 Day 의 마지막 블록이 같은 지역이면 그 블록 끝에, 아니면 새 블록을 만든다
        Attraction a = found.get(0);
        RegionKey key = RegionKey.of(a.getAreaCode(), a.getSiGunGuCode());
        int idx = -1;
        for (int i = regions.size() - 1; i >= 0; i--) {
            if (regions.get(i).getDayNo() == lastDay) {
                idx = regions.get(i).key().equals(key) ? i : -1;
                break;
            }
        }
        if (idx < 0) {
            PlanRegion r = new PlanRegion();
            r.setUid(newUid());
            r.setDayNo(lastDay);
            r.setSidoCode(key.sidoCode());
            r.setGugunCode(key.gugunCode());
            regions.add(r);
            idx = regions.size() - 1;
        }
        PlanItem item = new PlanItem();
        item.setUid(newUid());
        item.setDayNo(lastDay);
        item.setAttractionNo(attractionNo);
        item.setRegionIdx(idx);
        items.add(item);

        List<PlanItem> ordered = arrange(regions, items, transits);
        replaceAll(planId, regions, ordered, transits, returnTransitOf(all)); // 귀가 교통편도 그대로
    }

    @Override
    @Transactional
    public int copy(Member login, int planId, String title) {
        requirePersonalPlan(planId);
        return copyDetail(login, readPlan(planId, login, false), title);
    }

    @Override
    @Transactional
    public int copyFor(Member owner, int planId, String title) {
        // 여행방과 개인 계획 사이를 복사할 때는 소유자가 같아도 개인 출발지·귀가지를 가린다
        Plan src = findPlan(planId);
        List<PlanItem> items = planItemMapper.selectByPlan(planId);
        List<PlanRegion> regions = PlanRegions.attach(planRegionMapper.selectByPlan(planId), items);
        List<PlanTransit> all = planTransitMapper.selectByPlan(planId);
        boolean hasPrivateCost = !src.getUserId().equals(owner.getUserId()) || hasEndpoints(src, returnTransitOf(all));
        List<PlanTransit> transits = hideEndpoints(src, attachTransits(regions, all), items);
        if (hasPrivateCost) {
            hidePrivateCost(src, items, transits);
        }
        return copyDetail(owner, new PlanDetail(src, regions, items, transits, false), title);
    }

    private int copyDetail(Member owner, PlanDetail detail, String title) {
        Plan src = detail.getPlan();
        PlanRequest req = toCopyRequest(src, detail.getRegions(), detail.getItems(), detail.getTransits(), title);
        PlanTransit back = detail.getReturnTransit();
        req.setReturnTransit(back == null ? null : copyTransit(back));
        req.setMoveFare(src.getMoveFare());
        req.setMoveFarePublic(detail.isMine() ? src.getMoveFarePublic() : src.getMoveFare());
        req.setParkingCost(src.getParkingCost());
        if (!detail.isMine()) {
            req.setReturnMode("SAME");
        }
        return create(owner, req);
    }

    /** 복사 본문 : 블록·장소·교통편과 고른 경로·머무는 시간·고정까지 그대로, ID·uid 는 새로 (비공개로 시작) */
    static PlanRequest toCopyRequest(Plan src, List<PlanRegion> regions, List<PlanItem> items, List<PlanTransit> transits, String title) {
        PlanRequest req = new PlanRequest();
        String t = title == null || title.isBlank() ? src.getTitle() + " (복사)" : title.trim();
        req.setTitle(t.length() > 100 ? t.substring(0, 100) : t);
        req.setStartDate(src.getStartDate());
        req.setEndDate(src.getEndDate());
        req.setBudget(src.getBudget());
        req.setMemo(src.getMemo());
        req.setIsPublic(false);
        req.setDefaultMode(src.getDefaultMode());
        req.setAutoWalk(src.getAutoWalk());
        req.setDayStart(src.getDayStart());
        req.setDayStarts(new ArrayList<>(src.getDayStarts()));
        req.setOrigin(src.getOrigin());
        req.setReturnMode(src.getReturnMode());
        req.setReturnTo(src.getReturnTo());
        req.setReturnLegMode(src.getReturnLegMode());
        req.setReturnLegChoice(src.getReturnLegChoice());
        List<PlanRegion> rs = new ArrayList<>();
        for (PlanRegion r : regions) {
            PlanRegion c = new PlanRegion();
            c.setDayNo(r.getDayNo());
            c.setSidoCode(r.getSidoCode());
            c.setGugunCode(r.getGugunCode());
            c.setMode(r.getMode());
            rs.add(c);
        }
        List<PlanItem> is = new ArrayList<>();
        for (PlanItem it : items) {
            PlanItem c = new PlanItem();
            c.setDayNo(it.getDayNo());
            c.setRegionIdx(it.getRegionIdx());
            c.setAttractionNo(it.getAttractionNo());
            CustomPlace p = it.getPlace();
            c.setPlace(p == null ? null : new CustomPlace(p.getName(), p.getAddr(), p.getLat(), p.getLng(), p.getSidoCode(),
                    p.getGugunCode(), p.getKind(), p.getKakaoId()));
            c.setVisitTime(it.getVisitTime());
            c.setStayMinutes(it.getStayMinutes());
            c.setCost(it.getCost());
            c.setMemo(it.getMemo());
            c.setPinned(it.isPinned());
            c.setLegMode(it.getLegMode());
            c.setLegChoice(it.getLegChoice());
            is.add(c);
        }
        List<PlanTransit> ts = new ArrayList<>();
        for (PlanTransit tr : transits) {
            ts.add(copyTransit(tr));
        }
        req.setRegions(rs);
        req.setItems(is);
        req.setTransits(ts);
        return req;
    }

    /** 교통편 한 건 복사 (ID 는 비우고 도착 블록 위치·고른 경로까지) */
    private static PlanTransit copyTransit(PlanTransit tr) {
        PlanTransit c = new PlanTransit();
        c.setToRegionIdx(tr.getToRegionIdx());
        c.setMode(tr.getMode());
        c.setFromKey(tr.getFromKey());
        c.setToKey(tr.getToKey());
        c.setFromId(tr.getFromId());
        c.setFromName(tr.getFromName());
        c.setToId(tr.getToId());
        c.setToName(tr.getToName());
        c.setCarrier(tr.getCarrier());
        c.setVehicleNo(tr.getVehicleNo());
        c.setDepTime(tr.getDepTime());
        c.setArrTime(tr.getArrTime());
        c.setMinutes(tr.getMinutes());
        c.setFare(tr.getFare());
        c.setFromLat(tr.getFromLat());
        c.setFromLng(tr.getFromLng());
        c.setToLat(tr.getToLat());
        c.setToLng(tr.getToLng());
        c.setInChoice(tr.getInChoice());
        c.setOutChoice(tr.getOutChoice());
        return c;
    }

    // ------------------------------------------------------------------

    private void requirePersonalPlan(int id) {
        if (planMapper.isRoomProposal(id)) throw ApiException.notFound(PLAN_NOT_FOUND);
    }

    private Plan findPlan(int planId) {
        Plan plan = planMapper.selectById(planId);
        if (plan == null) {
            throw ApiException.notFound(PLAN_NOT_FOUND);
        }
        return plan;
    }

    private Plan findOwned(int planId, Member login) {
        Plan plan = findPlan(planId);
        requireOwner(plan, login);
        return plan;
    }

    private static void requireOwner(Plan plan, Member login) {
        if (!plan.getUserId().equals(login.getUserId())) {
            requirePublicPlan(plan);
            throw ApiException.forbidden("내 계획만 고칠 수 있어요.");
        }
    }

    private Plan toPlan(PlanRequest req) {
        Plan plan = new Plan();
        plan.setTitle(req.getTitle());
        plan.setStartDate(req.getStartDate());
        plan.setEndDate(req.getEndDate());
        plan.setBudget(req.getBudget());
        plan.setMemo(req.getMemo());
        plan.setIsPublic(Boolean.TRUE.equals(req.getIsPublic()));
        plan.setDefaultMode(req.getDefaultMode());
        plan.setAutoWalk(req.getAutoWalk());
        plan.setDayStart(req.getDayStart());
        plan.setDayStartsCsv(DayStarts.toCsv(req.getDayStarts()));
        plan.setOriginJson(PlaceJson.write(req.getOrigin()));
        plan.setReturnMode(req.getReturnMode());
        plan.setReturnToJson(PlaceJson.write(req.getReturnTo()));
        plan.setReturnLegMode(req.getReturnLegMode());
        plan.setReturnLegChoice(req.getReturnLegChoice());
        plan.setMoveFare(req.getMoveFare());
        plan.setMoveFarePublic(req.getMoveFarePublic());
        plan.setParkingCost(req.getParkingCost());
        return plan;
    }

    /** 검증 + 정리 : 제목 trim, 날짜·기간, 장소 Day 범위, seq 는 서버가 Day 별로 다시 매긴다 */
    void validate(PlanRequest req) {
        String title = req.getTitle() == null ? "" : req.getTitle().trim();
        if (title.isEmpty() || title.length() > 100) {
            throw ApiException.badRequest("제목은 1~100자로 입력해 주세요.");
        }
        req.setTitle(title);
        if (req.getStartDate() == null || req.getEndDate() == null) {
            throw ApiException.badRequest("출발일과 도착일을 골라 주세요.");
        }
        if (req.getEndDate().isBefore(req.getStartDate())) {
            throw ApiException.badRequest("도착일이 출발일보다 빨라요.");
        }
        long days = ChronoUnit.DAYS.between(req.getStartDate(), req.getEndDate()) + 1;
        if (days > MAX_DAYS) {
            throw ApiException.badRequest("여행 기간은 30일까지예요.");
        }
        if (req.getBudget() != null && req.getBudget() < 0) {
            throw ApiException.badRequest("예산은 0 이상이어야 해요.");
        }
        if (badCost(req.getMoveFare()) || badCost(req.getMoveFarePublic()) || badCost(req.getParkingCost())) {
            throw ApiException.badRequest("경비 값을 확인해 주세요.");
        }
        if (req.getMoveFare() != null && req.getMoveFarePublic() != null && req.getMoveFarePublic() > req.getMoveFare()) {
            req.setMoveFarePublic(req.getMoveFare()); // 공개용은 전체의 일부
        }

        if (req.getDefaultMode() == null) {
            req.setDefaultMode(DEFAULT_MODE);
        }
        if (!TravelMode.isValidOrNull(req.getDefaultMode())) {
            throw ApiException.badRequest("이동 수단을 확인해 주세요.");
        }
        if (req.getAutoWalk() == null) {
            req.setAutoWalk(true);
        }
        // Day 별 출발 시각 : Day 수를 넘으면 뒤를 자른다(기간을 줄인 경우), 형식이 틀리면 400
        List<String> starts = req.getDayStarts() == null ? new ArrayList<>() : new ArrayList<>(req.getDayStarts());
        while (starts.size() > days) {
            starts.remove(starts.size() - 1);
        }
        for (String s : starts) {
            if ("".equals(DayStarts.normalize(s))) {
                throw ApiException.badRequest("Day 출발 시각을 확인해 주세요 (HH:mm).");
            }
        }
        req.setDayStarts(starts);

        List<PlanItem> items = req.getItems() == null ? new ArrayList<>() : new ArrayList<>(req.getItems());
        if (items.size() > MAX_ITEMS) {
            throw ApiException.badRequest("장소는 100개까지 담을 수 있어요.");
        }
        for (PlanItem it : items) {
            if (it.getDayNo() < 1 || it.getDayNo() > days) {
                throw ApiException.badRequest("일정 일차가 여행 기간을 벗어났어요.");
            }
            if (it.getCost() != null && it.getCost() < 0) {
                throw ApiException.badRequest("비용은 0 이상이어야 해요.");
            }
            if (!TravelMode.isValidOrNull(it.getLegMode())) {
                throw ApiException.badRequest("이동 수단을 확인해 주세요.");
            }
            if (tooLong(it.getLegChoice(), MAX_CHOICE)) {
                throw ApiException.badRequest("고른 경로 정보가 너무 커요.");
            }
            if (it.getStayMinutes() != null && (it.getStayMinutes() < 0 || it.getStayMinutes() > 1440)) {
                throw ApiException.badRequest("체류 시간은 0~24시간이에요.");
            }
            checkPlace(it);
        }
        fillAreas(items);
        fillUids(items.stream().map(it -> new UidRef(it::getUid, it::setUid)).toList(), "장소");

        List<PlanRegion> regions = req.getRegions() == null ? new ArrayList<>() : new ArrayList<>(req.getRegions());
        boolean autoGrouped = regions.isEmpty();
        if (autoGrouped) {
            items.sort(Comparator.comparingInt(PlanItem::getDayNo)); // 안정 정렬 : 같은 Day 안 순서 유지
            regions = new ArrayList<>(PlanRegions.group(items));
        }
        validateRegions(regions, items, days);
        List<PlanTransit> transits = req.getTransits() == null ? new ArrayList<>() : new ArrayList<>(req.getTransits());
        validateEndpoints(req);
        if (autoGrouped && !transits.isEmpty()) {
            resolveDayTransits(transits, regions, req.getStartDate());
        }
        validateTransits(transits, regions.size(), req.getOrigin() != null);
        if (req.getReturnTransit() != null) {
            if (regions.isEmpty() || !hasReturn(req)) {
                throw ApiException.badRequest("귀가지가 없으면 귀가 교통편을 넣을 수 없어요.");
            }
            req.getReturnTransit().setToRegionIdx(null);
            checkTransit(req.getReturnTransit());
        }
        req.setItems(arrange(regions, items, transits));
        req.setRegions(regions);
        req.setTransits(transits);
    }

    /**
     * 관광지 또는 직접 고른 위치 둘 중 하나만. 위치는 이름 1~100자, 국내 좌표, 시도 코드, 종류 PLACE|HOTEL (없으면 PLACE)
     */
    static void checkPlace(PlanItem it) {
        CustomPlace p = it.getPlace();
        if ((it.getAttractionNo() == null) == (p == null)) {
            throw ApiException.badRequest("장소는 관광지 또는 직접 고른 위치 중 하나여야 해요.");
        }
        if (p == null) {
            return;
        }
        String name = p.getName() == null ? "" : p.getName().strip();
        if (name.isEmpty() || name.length() > MAX_PLACE_NAME) {
            throw ApiException.badRequest("위치 이름은 1~100자예요.");
        }
        p.setName(name);
        if (p.getAddr() != null) {
            p.setAddr(p.getAddr().strip().isEmpty() ? null : p.getAddr().strip());
        }
        if (tooLong(p.getAddr(), MAX_PLACE_ADDR)) {
            throw ApiException.badRequest("주소가 너무 길어요.");
        }
        boolean hiddenHotel = CustomPlace.HOTEL.equals(p.getKind()) && "숙소".equals(name)
                && p.getLat() == null && p.getLng() == null && p.getAddr() == null && p.getKakaoId() == null;
        if (!hiddenHotel && (p.getLat() == null || p.getLng() == null || badCoord(p.getLat(), p.getLng()))) {
            throw ApiException.badRequest("위치 좌표를 확인해 주세요.");
        }
        if (p.getSidoCode() == null) {
            throw ApiException.badRequest("위치의 지역을 확인해 주세요.");
        }
        if (p.getKind() == null) {
            p.setKind(CustomPlace.PLACE);
        }
        if (!CustomPlace.PLACE.equals(p.getKind()) && !CustomPlace.HOTEL.equals(p.getKind())) {
            throw ApiException.badRequest("위치 종류를 확인해 주세요.");
        }
        if (p.getKakaoId() != null && !p.getKakaoId().matches("[0-9]{1,20}")) {
            throw ApiException.badRequest("카카오 장소 번호를 확인해 주세요.");
        }
    }

    /**
     * 장소의 시도·구군 코드·이름을 채운다 (지역 블록 검증·자동 묶기).
     * 관광지는 DB 에서(없는 관광지면 400), 직접 고른 위치는 place 의 코드로(없는 시도·구군이면 400) — 표시 값(title·좌표)도 채운다
     */
    private void fillAreas(List<PlanItem> items) {
        Set<Integer> nos = items.stream().map(PlanItem::getAttractionNo).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Integer, Attraction> areas = nos.isEmpty() ? Map.of() : planItemMapper.selectAreas(nos).stream()
                .collect(Collectors.toMap(Attraction::getNo, Function.identity(), (x, y) -> x));
        if (areas.size() != nos.size()) {
            throw ApiException.badRequest("없는 관광지가 있어요.");
        }
        Map<String, Attraction> regionNames = new HashMap<>();
        for (PlanItem it : items) {
            CustomPlace p = it.getPlace();
            Attraction a;
            if (p == null) {
                a = areas.get(it.getAttractionNo());
            } else {
                a = regionNames.computeIfAbsent(p.getSidoCode() + "-" + p.getGugunCode(),
                        k -> planItemMapper.selectRegionName(p.getSidoCode(), p.getGugunCode()));
                if (a == null || (p.getGugunCode() != null && a.getGugunName() == null)) {
                    throw ApiException.badRequest("위치의 지역을 확인해 주세요.");
                }
                it.setTitle(p.getName());
                it.setLatitude(p.getLat());
                it.setLongitude(p.getLng());
                it.setContentTypeId(CustomPlace.HOTEL.equals(p.getKind()) ? HOTEL_TYPE : null);
            }
            it.setAreaCode(a.getAreaCode());
            it.setSiGunGuCode(p == null ? a.getSiGunGuCode() : p.getGugunCode());
            it.setSidoName(a.getSidoName());
            it.setGugunName(a.getGugunName());
        }
    }

    private void validateRegions(List<PlanRegion> regions, List<PlanItem> items, long days) {
        if (regions.size() > MAX_REGIONS) {
            throw ApiException.badRequest("지역 블록은 60개까지 만들 수 있어요.");
        }
        for (PlanRegion r : regions) {
            if (r.getDayNo() < 1 || r.getDayNo() > days) {
                throw ApiException.badRequest("일정 일차가 여행 기간을 벗어났어요.");
            }
            if (!TravelMode.isValidOrNull(r.getMode())) {
                throw ApiException.badRequest("이동 수단을 확인해 주세요.");
            }
            r.setGugunCode(r.key().gugunCode()); // 시 단위 지역의 구군 코드는 버린다
        }
        fillUids(regions.stream().map(r -> new UidRef(r::getUid, r::setUid)).toList(), "지역 블록");
        for (PlanItem it : items) {
            Integer idx = it.getRegionIdx();
            if (idx == null || idx < 0 || idx >= regions.size() || regions.get(idx).getDayNo() != it.getDayNo()) {
                throw ApiException.badRequest("장소의 지역 블록을 확인해 주세요.");
            }
            if (!regions.get(idx).key().equals(RegionKey.of(it.getAreaCode(), it.getSiGunGuCode()))) {
                throw ApiException.badRequest("지역 블록과 다른 지역의 장소가 있어요.");
            }
        }
    }

    /**
     * 블록을 Day 순(같은 Day 는 받은 순서)으로 제자리 정렬하고 seq 를 다시 매긴 뒤, 장소를 블록 순서대로 늘어놓고
     * Day 안 seq 를 1부터 다시 매긴다. 장소의 regionIdx 도 새 위치로 바뀐다.
     */
    static List<PlanItem> arrange(List<PlanRegion> regions, List<PlanItem> items) {
        return arrange(regions, items, new ArrayList<>());
    }

    /** 위와 같고, 교통편의 도착 블록 위치(toRegionIdx)도 새 위치로 바꾼다 */
    static List<PlanItem> arrange(List<PlanRegion> regions, List<PlanItem> items, List<PlanTransit> transits) {
        List<PlanRegion> old = new ArrayList<>(regions);
        regions.sort(Comparator.comparingInt(PlanRegion::getDayNo));
        Map<PlanRegion, Integer> now = new IdentityHashMap<>();
        for (int i = 0; i < regions.size(); i++) {
            now.put(regions.get(i), i);
        }
        PlanRegions.renumber(regions);

        List<PlanItem> ordered = new ArrayList<>(items);
        ordered.forEach(it -> it.setRegionIdx(now.get(old.get(it.getRegionIdx()))));
        transits.forEach(t -> t.setToRegionIdx(now.get(old.get(t.getToRegionIdx()))));
        ordered.sort(Comparator.comparingInt(PlanItem::getRegionIdx)); // 안정 정렬 : 블록 안 순서 유지
        Map<Integer, Integer> seqByDay = new HashMap<>();
        ordered.forEach(it -> it.setSeq(seqByDay.merge(it.getDayNo(), 1, Integer::sum)));
        return ordered;
    }

    private void replaceAll(int planId, List<PlanRegion> regions, List<PlanItem> items, List<PlanTransit> transits,
            PlanTransit returnTransit) {
        planTransitMapper.deleteByPlan(planId); // 교통편 → 장소 → 블록 순서로 전체 교체
        planItemMapper.deleteByPlan(planId);
        planRegionMapper.deleteByPlan(planId);
        saveAll(planId, regions, items, transits, returnTransit);
    }

    /** 귀가 교통편은 도착 블록 없이(to_region_id NULL) 같이 넣는다 */
    private void saveAll(int planId, List<PlanRegion> regions, List<PlanItem> items, List<PlanTransit> transits,
            PlanTransit returnTransit) {
        for (PlanRegion r : regions) {
            r.setPlanId(planId);
            r.setRegionId(null);
            planRegionMapper.insert(r);
        }
        items.forEach(it -> it.setRegionId(regions.get(it.getRegionIdx()).getRegionId()));
        if (!items.isEmpty()) {
            planItemMapper.insertBatch(planId, items);
        }
        List<PlanTransit> rows = new ArrayList<>(transits == null ? List.of() : transits);
        rows.forEach(t -> t.setToRegionId(regions.get(t.getToRegionIdx()).getRegionId()));
        if (returnTransit != null && !regions.isEmpty()) {
            returnTransit.setToRegionId(null);
            returnTransit.setToRegionIdx(null);
            rows.add(returnTransit);
        }
        if (!rows.isEmpty()) {
            planTransitMapper.insertBatch(planId, rows);
        }
    }

    /** uid 를 읽고 쓰는 손잡이 (블록·장소 공통 검사) */
    private record UidRef(java.util.function.Supplier<String> get, java.util.function.Consumer<String> set) {
    }

    /** 화면이 만든 uid 는 그대로(영문·숫자·하이픈 36자까지), 없으면 UUID 를 만든다. 같은 계획 안에서 겹치면 400 */
    private static void fillUids(List<UidRef> refs, String what) {
        Set<String> seen = new java.util.HashSet<>();
        for (UidRef ref : refs) {
            String u = ref.get().get();
            if (u == null || u.isBlank()) {
                u = newUid();
                ref.set().accept(u);
            } else if (!u.matches("[A-Za-z0-9-]{1,36}")) {
                throw ApiException.badRequest(what + " ID 형식을 확인해 주세요.");
            }
            if (!seen.add(u)) {
                throw ApiException.badRequest(what + " ID 가 겹쳐요.");
            }
        }
    }

    static String newUid() {
        return java.util.UUID.randomUUID().toString();
    }

    /**
     * 자동 지역 묶기 직후 toDayNo 만 있는 교통편을 해당 일차 첫 블록에 붙이고 앞·뒤 지역 키와 날짜를 맞춘다.
     * 도착 일차에 블록이 없거나 앞 블록이 없으면 버린다.
     */
    private static void resolveDayTransits(List<PlanTransit> transits, List<PlanRegion> regions, LocalDate startDate) {
        Map<Integer, Integer> firstIdxByDay = new HashMap<>();
        for (int i = 0; i < regions.size(); i++) {
            firstIdxByDay.putIfAbsent(regions.get(i).getDayNo(), i);
        }
        Set<Integer> usedIdx = new HashSet<>();
        for (PlanTransit t : transits) {
            if (t.getToRegionIdx() != null) {
                usedIdx.add(t.getToRegionIdx());
            }
        }
        Iterator<PlanTransit> it = transits.iterator();
        while (it.hasNext()) {
            PlanTransit t = it.next();
            if (t.getToRegionIdx() != null || t.getToDayNo() == null) {
                continue;
            }
            int dayNo = t.getToDayNo();
            Integer idx = firstIdxByDay.get(dayNo);
            if (idx == null || idx < 1 || !usedIdx.add(idx)) {
                it.remove();
                continue;
            }
            t.setToRegionIdx(idx);
            t.setToDayNo(null);
            t.setFromKey(regionKey(regions.get(idx - 1)));
            t.setToKey(regionKey(regions.get(idx)));
            alignTransitDate(t, startDate.plusDays(dayNo - 1L));
        }
    }

    /** RoomProposals 처럼 시작일이 바뀐 경로에서도 depTime·arrTime 날짜가 해당 일차와 맞게 맞춘다 */
    private static void alignTransitDate(PlanTransit t, LocalDate targetDate) {
        if (t.getDepTime() != null) {
            long shift = ChronoUnit.DAYS.between(t.getDepTime().toLocalDate(), targetDate);
            if (shift != 0) {
                t.setDepTime(t.getDepTime().plusDays(shift));
                if (t.getArrTime() != null) {
                    t.setArrTime(t.getArrTime().plusDays(shift));
                }
            }
        } else if (t.getArrTime() != null) {
            long shift = ChronoUnit.DAYS.between(t.getArrTime().toLocalDate(), targetDate);
            if (shift != 0) {
                t.setArrTime(t.getArrTime().plusDays(shift));
            }
        }
    }

    /** 프론트 utils/plan.js regionKey() 와 같은 형식 ("시도" 또는 "시도-구군") */
    static String regionKey(PlanRegion r) {
        RegionKey key = r.key();
        return key.sidoCode() <= 8
                ? String.valueOf(key.sidoCode())
                : key.sidoCode() + "-" + (key.gugunCode() == null ? "" : key.gugunCode());
    }

    /** 교통편 검증 : 도착 블록은 첫 블록이 아니고 블록마다 하나, 수단·요금·글자 수 */
    /** 첫 블록(0)으로 오는 교통편은 출발지가 있을 때만 (출발지 → 첫 지역) */
    private void validateTransits(List<PlanTransit> transits, int regionCount, boolean hasOrigin) {
        Set<Integer> seen = new java.util.HashSet<>();
        for (PlanTransit t : transits) {
            Integer idx = t.getToRegionIdx();
            if (idx == null || idx < (hasOrigin ? 0 : 1) || idx >= regionCount || !seen.add(idx)) {
                throw ApiException.badRequest("교통편의 도착 지역을 확인해 주세요.");
            }
            checkTransit(t);
        }
    }

    /** 귀가가 있는지 : PLACE 는 귀가지, SAME 은 출발지가 있어야 */
    private static boolean hasReturn(PlanRequest req) {
        return "PLACE".equals(req.getReturnMode()) ? req.getReturnTo() != null
                : "SAME".equals(req.getReturnMode()) && req.getOrigin() != null;
    }

    /**
     * 출발지·귀가지 : 위치 검증(이름·좌표·지역 코드), 종류는 HOME 으로 맞춤. returnMode 기본 SAME, PLACE 가 아니면 returnTo 는 버린다
     */
    void validateEndpoints(PlanRequest req) {
        String mode = req.getReturnMode() == null ? "SAME" : req.getReturnMode();
        if (!Set.of("SAME", "PLACE", "NONE").contains(mode)) {
            throw ApiException.badRequest("귀가 방식을 확인해 주세요.");
        }
        req.setReturnMode(mode);
        if (!"PLACE".equals(mode)) {
            req.setReturnTo(null);
        } else if (req.getReturnTo() == null) {
            throw ApiException.badRequest("귀가지를 골라 주세요.");
        }
        // 귀가 구간 이동 방법 : 돌아올 곳이 없으면 버린다
        if (!TravelMode.isValidOrNull(req.getReturnLegMode())) {
            throw ApiException.badRequest("이동 수단을 확인해 주세요.");
        }
        if (tooLong(req.getReturnLegChoice(), MAX_CHOICE)) {
            throw ApiException.badRequest("고른 경로 정보가 너무 커요.");
        }
        if (!hasReturn(req)) {
            req.setReturnLegMode(null);
            req.setReturnLegChoice(null);
        }
        for (CustomPlace p : java.util.Arrays.asList(req.getOrigin(), req.getReturnTo())) {
            if (p == null) {
                continue;
            }
            p.setKind(CustomPlace.HOME);
            PlanItem probe = new PlanItem(); // 장소와 같은 검사 (종류만 HOME)
            probe.setPlace(new CustomPlace(p.getName(), p.getAddr(), p.getLat(), p.getLng(), p.getSidoCode(), p.getGugunCode(),
                    CustomPlace.PLACE, p.getKakaoId()));
            checkPlace(probe);
            p.setName(probe.getPlace().getName());
            p.setAddr(probe.getPlace().getAddr());
            Attraction a = planItemMapper.selectRegionName(p.getSidoCode(), p.getGugunCode());
            if (a == null || (p.getGugunCode() != null && a.getGugunName() == null)) {
                throw ApiException.badRequest("출발지·귀가지의 지역을 확인해 주세요.");
            }
            p.setSidoName(a.getSidoName()); // 화면 표시·역 찾기용 (보낸 값이 아니라 DB 이름)
            p.setGugunName(p.getGugunCode() == null ? null : a.getGugunName());
        }
    }

    private static void checkTransit(PlanTransit t) {
        if (t.getMode() == null || !PlanTransit.MODES.contains(t.getMode())) {
            throw ApiException.badRequest("교통 수단을 확인해 주세요.");
        }
        if (t.getFare() != null && t.getFare() < 0 || t.getMinutes() != null && t.getMinutes() < 0
                || badCoord(t.getFromLat(), t.getFromLng()) || badCoord(t.getToLat(), t.getToLng())) {
            throw ApiException.badRequest("교통편 요금·시간을 확인해 주세요.");
        }
        if (tooLong(t.getFromName(), 50) || tooLong(t.getToName(), 50) || tooLong(t.getCarrier(), 50)
                || tooLong(t.getVehicleNo(), 30) || tooLong(t.getFromId(), 30) || tooLong(t.getToId(), 30)
                || tooLong(t.getFromKey(), 20) || tooLong(t.getToKey(), 20)
                || tooLong(t.getInChoice(), MAX_CHOICE) || tooLong(t.getOutChoice(), MAX_CHOICE)) {
            throw ApiException.badRequest("교통편 정보가 너무 길어요.");
        }
    }

    /** 좌표가 있으면 국내 범위여야 한다 (둘 다 없으면 통과) */
    private static boolean badCoord(Double lat, Double lng) {
        if (lat == null && lng == null) {
            return false;
        }
        return lat == null || lng == null || lat < 32 || lat > 39.5 || lng < 124 || lng > 132;
    }

    /** 화면 계산 경비 값 : 0 ~ 1억 원 (null = 모름) */
    static boolean badCost(Integer v) {
        return v != null && (v < 0 || v > MAX_COST);
    }

    private static boolean tooLong(String s, int max) {
        return s != null && s.length() > max;
    }

    /** 저장된 교통편의 도착 블록 번호(toRegionId) → 응답 위치(toRegionIdx). 블록을 못 찾으면 뺀다 */
    static List<PlanTransit> attachTransits(List<PlanRegion> regions, List<PlanTransit> transits) {
        Map<Integer, Integer> idx = new HashMap<>();
        for (int i = 0; i < regions.size(); i++) {
            if (regions.get(i).getRegionId() != null) {
                idx.put(regions.get(i).getRegionId(), i);
            }
        }
        List<PlanTransit> out = new ArrayList<>();
        for (PlanTransit t : transits) {
            Integer i = idx.get(t.getToRegionId());
            if (i != null) {
                t.setToRegionIdx(i);
                out.add(t);
            }
        }
        return out;
    }
}
