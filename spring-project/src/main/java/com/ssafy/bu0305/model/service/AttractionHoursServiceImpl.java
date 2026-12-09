package com.ssafy.bu0305.model.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import com.ssafy.bu0305.external.BusinessHoursParser;
import com.ssafy.bu0305.external.TourIntroClient;
import com.ssafy.bu0305.external.TourIntroClient.RawIntro;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.AttractionHours;
import com.ssafy.bu0305.model.dto.AttractionHoursRow;
import com.ssafy.bu0305.model.mapper.AttractionHoursMapper;
import com.ssafy.bu0305.model.mapper.AttractionMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 관광지 영업시간·휴무일·브레이크타임 서비스 (F4·D6).
 * - DB 캐시(`attraction_hours`)가 유효하면 그대로 반환한다 (OK 30일, EMPTY 7일).
 * - 캐시가 없거나 만료됐고 관광공사 키가 있으면 detailIntro2 로 조회해 DB 에 저장한다.
 * - 키 없음·권한 없음·일시 오류·테이블 미적용 시 예외나 경고 없이 조용히 빈 정보로 넘어간다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AttractionHoursServiceImpl implements AttractionHoursService {

    static final int OK_TTL_DAYS = 30;
    static final int EMPTY_TTL_DAYS = 7;
    static final int MAX_BATCH_NOS = 50;
    static final int MAX_REMOTE_PER_BATCH = 10;

    private static final String STATUS_OK = "OK";
    private static final String STATUS_EMPTY = "EMPTY";
    private static final int OPEN_MAX_LEN = 300;
    private static final int REST_MAX_LEN = 200;
    private static final int BREAK_MAX_LEN = 120;

    private final AttractionHoursMapper hoursMapper;
    private final AttractionMapper attractionMapper;
    private final TourIntroClient tourIntroClient;
    private final Clock clock;

    @Override
    public AttractionHours getHours(int attractionNo) {
        if (attractionNo <= 0) {
            return AttractionHours.unavailable(attractionNo);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        AttractionHoursRow cached = findCachedSafely(attractionNo);
        if (isFresh(cached, now)) {
            return toDto(cached);
        }
        if (!tourIntroClient.isAvailable()) {
            return cached != null ? toDto(cached) : AttractionHours.unavailable(attractionNo);
        }
        Attraction attraction = attractionMapper.selectByNo(attractionNo);
        if (attraction == null || attraction.getContentId() == null || attraction.getContentTypeId() == null) {
            return cached != null ? toDto(cached) : AttractionHours.unavailable(attractionNo);
        }
        return fetchAndCache(attraction, now)
                .orElseGet(() -> cached != null ? toDto(cached) : AttractionHours.unavailable(attractionNo));
    }

    @Override
    public Map<Integer, AttractionHours> getHoursBatch(List<Integer> attractionNos) {
        if (attractionNos == null || attractionNos.isEmpty()) {
            return Map.of();
        }
        List<Integer> nos = attractionNos.stream()
                .filter(n -> n != null && n > 0)
                .distinct()
                .limit(MAX_BATCH_NOS)
                .toList();
        if (nos.isEmpty()) {
            return Map.of();
        }

        LocalDateTime now = LocalDateTime.now(clock);
        Map<Integer, AttractionHoursRow> cachedMap = findCachedBatchSafely(nos);
        Map<Integer, AttractionHours> result = new LinkedHashMap<>();
        List<Integer> toFetch = new ArrayList<>();

        for (Integer no : nos) {
            AttractionHoursRow row = cachedMap.get(no);
            if (isFresh(row, now)) {
                AttractionHours dto = toDto(row);
                if (dto.available()) {
                    result.put(no, dto);
                }
            } else {
                if (row != null) {
                    AttractionHours staleDto = toDto(row);
                    if (staleDto.available()) {
                        result.put(no, staleDto);
                    }
                }
                toFetch.add(no);
            }
        }

        if (!toFetch.isEmpty() && tourIntroClient.isAvailable()) {
            List<Integer> remoteTarget = toFetch.size() > MAX_REMOTE_PER_BATCH
                    ? toFetch.subList(0, MAX_REMOTE_PER_BATCH)
                    : toFetch;
            List<Attraction> attrs = attractionMapper.selectByNos(remoteTarget);
            if (attrs != null) {
                for (Attraction a : attrs) {
                    if (a == null || a.getContentId() == null || a.getContentTypeId() == null) {
                        continue;
                    }
                    fetchAndCache(a, now).ifPresent(dto -> {
                        if (dto.available()) {
                            result.put(a.getNo(), dto);
                        } else {
                            result.remove(a.getNo());
                        }
                    });
                }
            }
        }

        return result;
    }

    private Optional<AttractionHours> fetchAndCache(Attraction attraction, LocalDateTime now) {
        Optional<RawIntro> rawOpt = tourIntroClient.fetch(attraction.getContentId(), attraction.getContentTypeId());
        if (rawOpt.isEmpty()) {
            // 키·권한·네트워크 오류일 때는 캐시를 덮지 않고 조용히 넘어간다
            return Optional.empty();
        }
        RawIntro raw = rawOpt.get();
        String openHours = BusinessHoursParser.cleanHtml(raw.openHours(), OPEN_MAX_LEN);
        String restDate = BusinessHoursParser.cleanHtml(raw.restDate(), REST_MAX_LEN);
        String breakTime = BusinessHoursParser.extractBreakTime(openHours, restDate);
        if (breakTime != null && breakTime.length() > BREAK_MAX_LEN) {
            breakTime = breakTime.substring(0, BREAK_MAX_LEN);
        }
        List<String> closedDays = BusinessHoursParser.parseClosedDays(restDate);
        boolean hasInfo = openHours != null || restDate != null || breakTime != null || !closedDays.isEmpty();

        AttractionHoursRow row = new AttractionHoursRow();
        row.setAttractionNo(attraction.getNo());
        row.setContentId(attraction.getContentId());
        row.setOpenHours(openHours);
        row.setRestDate(restDate);
        row.setBreakTime(breakTime);
        row.setClosedDays(BusinessHoursParser.toCsv(closedDays));
        row.setFetchedAt(now);
        row.setStatus(hasInfo ? STATUS_OK : STATUS_EMPTY);

        saveSafely(row);
        return Optional.of(toDto(row));
    }

    private AttractionHoursRow findCachedSafely(int attractionNo) {
        try {
            return hoursMapper.selectByNo(attractionNo);
        } catch (DataAccessException e) {
            log.debug("attraction_hours 조회 생략 (테이블 미적용 또는 일시 오류): {}", e.getMessage());
            return null;
        }
    }

    private Map<Integer, AttractionHoursRow> findCachedBatchSafely(List<Integer> nos) {
        try {
            List<AttractionHoursRow> rows = hoursMapper.selectByNos(nos);
            Map<Integer, AttractionHoursRow> map = new HashMap<>();
            if (rows != null) {
                for (AttractionHoursRow r : rows) {
                    if (r != null) {
                        map.put(r.getAttractionNo(), r);
                    }
                }
            }
            return map;
        } catch (DataAccessException e) {
            log.debug("attraction_hours 일괄 조회 생략 (테이블 미적용 또는 일시 오류): {}", e.getMessage());
            return Map.of();
        }
    }

    private void saveSafely(AttractionHoursRow row) {
        try {
            hoursMapper.upsert(row);
        } catch (DataAccessException e) {
            log.debug("attraction_hours 캐시 저장 생략: {}", e.getMessage());
        }
    }

    private static boolean isFresh(AttractionHoursRow row, LocalDateTime now) {
        if (row == null || row.getFetchedAt() == null) {
            return false;
        }
        int ttlDays = STATUS_OK.equals(row.getStatus()) ? OK_TTL_DAYS : EMPTY_TTL_DAYS;
        return row.getFetchedAt().plusDays(ttlDays).isAfter(now);
    }

    private static AttractionHours toDto(AttractionHoursRow row) {
        List<String> closed = BusinessHoursParser.fromCsv(row.getClosedDays());
        boolean available = STATUS_OK.equals(row.getStatus())
                && (row.getOpenHours() != null || row.getRestDate() != null
                        || row.getBreakTime() != null || !closed.isEmpty());
        return new AttractionHours(
                row.getAttractionNo(),
                row.getOpenHours(),
                row.getRestDate(),
                row.getBreakTime(),
                closed,
                available);
    }
}
