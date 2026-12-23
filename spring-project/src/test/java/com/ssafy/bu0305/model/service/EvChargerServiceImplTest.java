package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.config.EnjoyTripProperties;
import com.ssafy.bu0305.external.EvChargerClient;
import com.ssafy.bu0305.model.dto.EvChargerResponse;
import com.ssafy.bu0305.model.dto.EvStation;
import com.ssafy.bu0305.model.dto.RawCharger;

/** 네트워크 없이 샘플 JSON(classpath:sample/ev-sample.json)으로 묶기·상태 계산을 검증 */
class EvChargerServiceImplTest {

    private final EvChargerClient client = new EvChargerClient(null);
    private final List<RawCharger> sample = client.loadSample();

    @Test
    void 샘플_JSON을_읽어_충전기_수만큼_행을_만든다() {
        assertEquals(61, sample.size());
        assertEquals("SAMPLE001", sample.get(0).statId());
    }

    @Test
    void 반경_안의_충전소만_거리순으로_충전기를_묶어_돌려준다() {
        // 강릉 안목(37.7726, 128.9473) 기준 3km : 안목 + 경포(약 5km 이상이면 제외)
        List<EvStation> list = EvChargerServiceImpl.group(sample, 37.7726, 128.9473, 3);

        assertEquals(1, list.size());
        EvStation s = list.get(0);
        assertEquals("강릉 안목 공영주차장", s.statNm());
        assertEquals(4, s.total());
        assertEquals(3, s.available());   // 상태 2(충전대기) 3대
        assertEquals(1, s.charging());    // 상태 3(충전중) 1대
        assertEquals("ok", s.state());
        assertTrue(s.fast());
    }

    @Test
    void 모두_점검중이고_완속뿐이면_off_이고_급속이_아니다() {
        List<EvStation> list = EvChargerServiceImpl.group(sample, 37.7960, 128.9040, 1);

        assertEquals(1, list.size());
        EvStation s = list.get(0);
        assertEquals(2, s.broken());
        assertEquals("off", s.state());
        assertFalse(s.fast());
    }

    @Test
    void 서비스는_키가_없으면_mock_표시와_함께_샘플을_돌려준다() {
        EnjoyTripProperties props = new EnjoyTripProperties(
                new EnjoyTripProperties.Api("", "", false), new EnjoyTripProperties.Upload("./uploads"));
        EvChargerServiceImpl service = new EvChargerServiceImpl(client, props);

        EvChargerResponse res = service.stations(37.5775, 126.9769, 5);

        assertTrue(res.mock());
        assertFalse(res.stations().isEmpty());
        assertEquals("경복궁 주변 공영주차장", res.stations().get(0).statNm());
    }

    // ------------------------------------------------------------------ 실시간 (키 있음)

    private EvChargerServiceImpl live(EvChargerClient c) {
        EnjoyTripProperties props = new EnjoyTripProperties(
                new EnjoyTripProperties.Api("", "key", false), new EnjoyTripProperties.Upload("./uploads"));
        EvChargerServiceImpl s = new EvChargerServiceImpl(c, props);
        s.firstWaitMs = 300;
        return s;
    }

    private EvChargerClient fakeClient(java.util.function.Supplier<List<RawCharger>> fetch) {
        EvChargerClient c = org.mockito.Mockito.mock(EvChargerClient.class);
        org.mockito.Mockito.when(c.loadSample()).thenReturn(sample);
        org.mockito.Mockito.when(c.fetch(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString()))
                .thenAnswer(inv -> {
                    List<RawCharger> rows = fetch.get();
                    return "11110".equals(inv.getArgument(0)) ? rows : List.of(); // 경복궁이 있는 종로구에만 있다
                });
        return c;
    }

    /** 샘플에서 서울 충전기 하나만 남긴 "실제" 응답 흉내 */
    private List<RawCharger> realOne() {
        return sample.stream().filter(r -> "경복궁 주변 공영주차장".equals(r.statNm())).toList();
    }

    @Test
    void 실시간_첫_조회가_제때_오면_실제_데이터() {
        EvChargerResponse res = live(fakeClient(this::realOne)).stations(37.5775, 126.9769, 5);

        assertFalse(res.mock());
        assertEquals(1, res.stations().size());
        assertEquals(null, res.notice());
    }

    @Test
    void 실시간_첫_조회가_실패하면_샘플과_안내() {
        EvChargerResponse res = live(fakeClient(() -> {
            throw new com.ssafy.bu0305.exception.ExternalApiException("x");
        })).stations(37.5775, 126.9769, 5);

        assertTrue(res.mock());
        assertFalse(res.stations().isEmpty());
        assertEquals(EvChargerServiceImpl.FAILED_NOTICE, res.notice());
    }

    @Test
    void 실시간_첫_조회가_늦으면_샘플을_보여_주고_다_받으면_다음부터_실제() throws Exception {
        java.util.concurrent.CountDownLatch gate = new java.util.concurrent.CountDownLatch(1);
        EvChargerServiceImpl s = live(fakeClient(() -> {
            try {
                gate.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return realOne();
        }));

        EvChargerResponse first = s.stations(37.5775, 126.9769, 5);
        assertTrue(first.mock());
        assertEquals(EvChargerServiceImpl.LOADING_NOTICE, first.notice());

        gate.countDown();
        s.refresh("11110", "key").get(2, java.util.concurrent.TimeUnit.SECONDS); // 진행 중인 같은 요청을 기다린다
        EvChargerResponse second = s.stations(37.5775, 126.9769, 5);
        assertFalse(second.mock());
        assertEquals(1, second.stations().size());
    }

    @Test
    void 오래된_데이터는_바로_보여_주고_뒤에서_새로_받는다() throws Exception {
        java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        EvChargerClient c = fakeClient(() -> {
            calls.incrementAndGet();
            return realOne();
        });
        EvChargerServiceImpl s = live(c);
        s.stations(37.5775, 126.9769, 5);   // 처음 받기
        int first = calls.get();
        s.stations(37.5775, 126.9769, 5);   // 신선함 → 다시 안 받음
        assertEquals(first, calls.get());

        s.freshMs = 0;
        Thread.sleep(5);
        EvChargerResponse stale = s.stations(37.5775, 126.9769, 5); // 오래됨 → 바로 응답 + 뒤에서 받기
        assertFalse(stale.mock());
        s.refresh("11110", "key").get(2, java.util.concurrent.TimeUnit.SECONDS);
        assertTrue(calls.get() > first);
    }

    private static RawCharger charger(String id, double lat, double lng) {
        return new RawCharger(id, id, "01", "04", "주소", String.valueOf(lat), String.valueOf(lng), null, null, "2", null);
    }

    @Test
    void 가까운_50곳을_찾으면_먼_시군구는_받지_않는다() {
        List<String> asked = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        EvChargerClient c = org.mockito.Mockito.mock(EvChargerClient.class);
        org.mockito.Mockito.when(c.fetch(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString()))
                .thenAnswer(inv -> {
                    asked.add(inv.getArgument(0));
                    return java.util.stream.IntStream.range(0, 60)
                            .mapToObj(i -> charger(inv.getArgument(0) + "-" + i, 37.5665, 126.978)).toList();
                });
        EvChargerResponse res = live(c).stations(37.5665, 126.978, 20);

        assertEquals(50, res.stations().size());
        int near = com.ssafy.bu0305.util.EvDistricts.within(37.5665, 126.978, 20).size();
        assertTrue(asked.size() <= 9 && asked.size() < near, asked.size() + " / " + near);
    }

    @Test
    void 일부_시군구만_받으면_실제_정보와_안내를_함께_준다() {
        EvChargerClient c = org.mockito.Mockito.mock(EvChargerClient.class);
        org.mockito.Mockito.when(c.fetch(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString()))
                .thenAnswer(inv -> {
                    if ("11140".equals(inv.getArgument(0))) {
                        return List.of(charger("A", 37.5665, 126.978));
                    }
                    throw new com.ssafy.bu0305.exception.ExternalApiException("x");
                });
        EvChargerResponse res = live(c).stations(37.5665, 126.978, 1);

        assertFalse(res.mock());
        assertEquals(1, res.stations().size());
        assertEquals(EvChargerServiceImpl.PARTIAL_NOTICE, res.notice());
    }

    @Test
    void 광주도_시군구를_찾고_바다에서는_빈_목록이다() {
        var gwangju = com.ssafy.bu0305.util.EvDistricts.within(35.16, 126.85, 5);
        assertFalse(gwangju.isEmpty());
        assertTrue(gwangju.stream().allMatch(d -> d.zscode().startsWith("12")));
        assertTrue(com.ssafy.bu0305.util.EvDistricts.within(35.0, 130.5, 20).isEmpty());
    }

    @Test
    void 반경은_1에서_20_사이로_보정된다() {
        EnjoyTripProperties props = new EnjoyTripProperties(
                new EnjoyTripProperties.Api("", "", true), new EnjoyTripProperties.Upload("./uploads"));
        EvChargerServiceImpl service = new EvChargerServiceImpl(client, props);

        // 서울 시내 3곳이 20km 안, 반경 999 를 줘도 20km 로 보정 (부산 등 멀리 있는 충전소는 제외)
        List<EvStation> near = service.stations(37.5665, 126.9780, 999).stations();
        assertTrue(near.stream().allMatch(s -> s.distanceKm() <= 20));
        assertTrue(near.size() >= 3);
    }
}
