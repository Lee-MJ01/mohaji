package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.exception.ExternalApiException;
import com.ssafy.bu0305.external.KakaoLocalClient.NearPlace;
import com.ssafy.bu0305.external.PublicParkingClient;
import com.ssafy.bu0305.external.PublicParkingClient.PageResult;
import com.ssafy.bu0305.external.PublicParkingClient.PublicParking;
import com.ssafy.bu0305.model.dto.ParkingDtos.ParkingFee;

class ParkingFeeIndexTest {

    private static final ParkingFee FEE_A = new ParkingFee(false, 30, 1000, 10, 500, 10000);
    private static final ParkingFee FEE_B = new ParkingFee(false, 60, 2000, 30, 1000, 15000);

    @Test
    void 색인_매칭은_100m_이내_유사도_우선이되_50m_이내는_이름이_달라도_채택한다() {
        NearPlace place = new NearPlace("1", "경복궁 주차장", "서울", 37.57900, 126.97900, 100, null);

        // 100m 이내: 이름 유사도 높은 후보(약 78m)가 이름 다른 가까운 후보(약 22m)보다 우선
        PublicParking farSame = new PublicParking("경복궁 공영주차장", "서울", 37.57970, 126.97900, FEE_A);
        PublicParking nearOther = new PublicParking("세종로제1노외", "서울", 37.57920, 126.97900, FEE_B);
        assertEquals(FEE_A, ParkingFeeIndex.matchFee(place, List.of(nearOther, farSame)));

        // 유사도 0.3 미만이어도 50m 이내(약 22m)면 채택
        assertEquals(FEE_B, ParkingFeeIndex.matchFee(place, List.of(nearOther)));

        // 유사도 0.3 미만이고 50m 초과(약 78m)면 거절
        PublicParking midOther = new PublicParking("세종로제1노외", "서울", 37.57970, 126.97900, FEE_B);
        assertNull(ParkingFeeIndex.matchFee(place, List.of(midOther)));

        // 100m 초과(약 133m)는 이름이 똑같아도 거절
        PublicParking over100m = new PublicParking("경복궁 주차장", "서울", 37.58020, 126.97900, FEE_A);
        assertNull(ParkingFeeIndex.matchFee(place, List.of(over100m)));
    }

    @Test
    void 첫_요청은_로딩_중_null을_돌려주고_동시_중복_로딩을_막으며_완료_후_여러_쪽에서_매칭한다() {
        PublicParkingClient client = mock(PublicParkingClient.class);
        PublicParking p1 = new PublicParking("경복궁 공영주차장", "서울", 37.5791, 126.9791, FEE_A);
        PublicParking p2 = new PublicParking("창덕궁 공영주차장", "서울", 37.5820, 126.9910, FEE_B);
        when(client.fetchPage(1, 1000, "key")).thenReturn(new PageResult(List.of(p1), 1500));
        when(client.fetchPage(2, 1000, "key")).thenReturn(new PageResult(List.of(p2), 1500));

        List<Runnable> queued = new ArrayList<>();
        ParkingFeeIndex index = new ParkingFeeIndex(client, queued::add, Clock.fixed(Instant.parse("2026-12-08T00:00:00Z"), ZoneId.of("UTC")));
        NearPlace near1 = new NearPlace("1", "경복궁 주차장", "서울", 37.5790, 126.9790, 80, null);
        NearPlace near2 = new NearPlace("2", "창덕궁 주차장", "서울", 37.5820, 126.9911, 50, null);

        // 서버 시작 시에는 호출하지 않음 -> 첫 요청에서 백그라운드 적재 예약, 응답은 null
        assertNull(index.find(near1, "key"));
        assertNull(index.find(near2, "key")); // 로딩 중 두 번째 요청은 중복 적재하지 않음
        assertEquals(1, queued.size());

        // 백그라운드 적재 완료
        queued.get(0).run();

        assertEquals(FEE_A, index.find(near1, "key"));
        assertEquals(FEE_B, index.find(near2, "key"));
        verify(client, times(1)).fetchPage(1, 1000, "key");
        verify(client, times(1)).fetchPage(2, 1000, "key");
    }

    @Test
    void 적재_실패_후_10분은_다시_받지_않고_그_뒤_요청에서_재시도한다() {
        PublicParkingClient client = mock(PublicParkingClient.class);
        PublicParking row = new PublicParking("경복궁 공영주차장", "서울", 37.5791, 126.9791, FEE_A);
        when(client.fetchPage(1, 1000, "key"))
                .thenThrow(new ExternalApiException("장애"))
                .thenReturn(new PageResult(List.of(row), 1));

        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-08T00:00:00Z"));
        Clock clock = new Clock() {
            @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
            @Override public Clock withZone(ZoneId zone) { return this; }
            @Override public Instant instant() { return now.get(); }
        };
        // 즉시 실행 Executor로 동기 실행
        ParkingFeeIndex index = new ParkingFeeIndex(client, Runnable::run, clock);
        NearPlace place = new NearPlace("1", "경복궁 주차장", "서울", 37.5790, 126.9790, 80, null);

        // 1차 시도 실패 → null
        assertNull(index.find(place, "key"));
        // 실패 직후에는 다시 받지 않음
        assertNull(index.find(place, "key"));
        verify(client, times(1)).fetchPage(1, 1000, "key");
        // 10분 뒤 재시도 → 적재 성공 (트리거한 요청은 null, 다음 조회에서 매칭)
        now.set(now.get().plus(Duration.ofMinutes(10)));
        assertNull(index.find(place, "key"));
        assertEquals(FEE_A, index.find(place, "key"));
        verify(client, times(2)).fetchPage(1, 1000, "key");
    }

    @Test
    void 스물네시간_지나면_다음_요청에서_색인을_다시_받는다() {
        PublicParkingClient client = mock(PublicParkingClient.class);
        PublicParking row1 = new PublicParking("경복궁 공영주차장", "서울", 37.5791, 126.9791, FEE_A);
        PublicParking row2 = new PublicParking("경복궁 공영주차장", "서울", 37.5791, 126.9791, FEE_B);
        when(client.fetchPage(1, 1000, "key"))
                .thenReturn(new PageResult(List.of(row1), 1))
                .thenReturn(new PageResult(List.of(row2), 1));

        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-08T00:00:00Z"));
        Clock clock = new Clock() {
            @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
            @Override public Clock withZone(ZoneId zone) { return this; }
            @Override public Instant instant() { return now.get(); }
        };

        ParkingFeeIndex index = new ParkingFeeIndex(client, Runnable::run, clock);
        NearPlace place = new NearPlace("1", "경복궁 주차장", "서울", 37.5790, 126.9790, 80, null);

        assertNull(index.find(place, "key"));
        assertEquals(FEE_A, index.find(place, "key"));

        // 24시간 경과
        now.set(now.get().plus(Duration.ofHours(24)));
        // 다시 받는 동안에는 이전 색인으로 답한다
        assertEquals(FEE_A, index.find(place, "key"));
        assertEquals(FEE_B, index.find(place, "key"));
        verify(client, times(2)).fetchPage(1, 1000, "key");
    }

    @Test
    void 전국표준에_부산요금이_비어있으면_부산공영주차장_색인으로_채운다() {
        PublicParkingClient national = mock(PublicParkingClient.class);
        com.ssafy.bu0305.external.BusanParkingClient busan = mock(com.ssafy.bu0305.external.BusanParkingClient.class);
        when(national.fetchPage(1, 1000, "key")).thenReturn(new PageResult(
                List.of(new PublicParking("해운대 공영주차장", "부산 해운대구", 35.1587, 129.1604, null)), 1));
        when(busan.fetchPage(1, 1000, "key")).thenReturn(new PageResult(
                List.of(new PublicParking("해운대 공영주차장", "부산 해운대구", 35.1587, 129.1604, FEE_A)), 1));

        Clock clock = Clock.fixed(Instant.parse("2026-12-09T00:00:00Z"), ZoneId.of("UTC"));
        ParkingFeeIndex index = new ParkingFeeIndex(national, busan, Runnable::run, clock);
        NearPlace target = new NearPlace("1", "해운대 공영주차장", "부산", 35.1587, 129.1604, 50, null);

        assertNull(index.find(target, "key"));
        assertEquals(FEE_A, index.find(target, "key"));
    }
}
