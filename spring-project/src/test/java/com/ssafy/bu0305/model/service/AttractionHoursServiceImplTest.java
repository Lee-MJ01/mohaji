package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;

import com.ssafy.bu0305.external.TourIntroClient;
import com.ssafy.bu0305.external.TourIntroClient.RawIntro;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.AttractionHours;
import com.ssafy.bu0305.model.dto.AttractionHoursRow;
import com.ssafy.bu0305.model.mapper.AttractionHoursMapper;
import com.ssafy.bu0305.model.mapper.AttractionMapper;

/** F4·D6: 영업시간 DB 캐시 및 키 없음·오류 무경고 처리 단위 테스트 */
class AttractionHoursServiceImplTest {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-09T05:00:00Z"), KST);

    AttractionHoursMapper hoursMapper;
    AttractionMapper attractionMapper;
    TourIntroClient tourIntroClient;
    AttractionHoursServiceImpl service;

    @BeforeEach
    void setUp() {
        hoursMapper = mock(AttractionHoursMapper.class);
        attractionMapper = mock(AttractionMapper.class);
        tourIntroClient = mock(TourIntroClient.class);
        service = new AttractionHoursServiceImpl(hoursMapper, attractionMapper, tourIntroClient, FIXED_CLOCK);
    }

    @Test
    void 유효한_DB_캐시가_있으면_외부_API를_부르지_않는다() {
        AttractionHoursRow row = new AttractionHoursRow();
        row.setAttractionNo(10);
        row.setOpenHours("09:00 ~ 18:00");
        row.setRestDate("매주 월요일");
        row.setClosedDays("MON");
        row.setStatus("OK");
        row.setFetchedAt(LocalDateTime.now(FIXED_CLOCK).minusDays(3));
        when(hoursMapper.selectByNo(10)).thenReturn(row);

        AttractionHours res = service.getHours(10);

        assertTrue(res.available());
        assertEquals(List.of("MON"), res.closedDays());
        verify(tourIntroClient, never()).fetch(any(), any());
    }

    @Test
    void 캐시_없을_때_관광공사_응답을_파싱해_DB에_저장한다() {
        when(hoursMapper.selectByNo(20)).thenReturn(null);
        when(tourIntroClient.isAvailable()).thenReturn(true);
        Attraction a = new Attraction();
        a.setNo(20);
        a.setContentId(12345);
        a.setContentTypeId(39);
        when(attractionMapper.selectByNo(20)).thenReturn(a);
        when(tourIntroClient.fetch(12345, 39)).thenReturn(Optional.of(
                new RawIntro("11:00 ~ 21:00<br>브레이크타임 15:00 ~ 17:00", "매주 화요일 휴무")));

        AttractionHours res = service.getHours(20);

        assertTrue(res.available());
        assertEquals("15:00~17:00", res.breakTime());
        assertEquals(List.of("TUE"), res.closedDays());

        ArgumentCaptor<AttractionHoursRow> cap = ArgumentCaptor.forClass(AttractionHoursRow.class);
        verify(hoursMapper).upsert(cap.capture());
        assertEquals("OK", cap.getValue().getStatus());
        assertEquals("TUE", cap.getValue().getClosedDays());
    }

    @Test
    void 키가_없거나_외부_호출이_실패하면_경고_없이_available_false로_넘어간다() {
        when(hoursMapper.selectByNo(30)).thenReturn(null);
        when(tourIntroClient.isAvailable()).thenReturn(false);

        AttractionHours res = service.getHours(30);

        assertFalse(res.available());
        assertEquals(List.of(), res.closedDays());
        verify(hoursMapper, never()).upsert(any());
    }

    @Test
    void 테이블이_아직_없어_DB_예외가_나도_조용히_빈_결과를_반환한다() {
        when(hoursMapper.selectByNos(any())).thenThrow(new DataAccessResourceFailureException("no table"));
        when(tourIntroClient.isAvailable()).thenReturn(false);

        Map<Integer, AttractionHours> batch = service.getHoursBatch(List.of(10, 20));

        assertTrue(batch.isEmpty());
    }
}
