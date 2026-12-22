package com.ssafy.bu0305.model.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.ssafy.bu0305.config.EnjoyTripProperties;
import com.ssafy.bu0305.config.RequestBudget;
import com.ssafy.bu0305.config.RequestBudget.Quota;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.exception.ExternalApiException;
import com.ssafy.bu0305.model.dto.DailyWeather;
import com.ssafy.bu0305.model.dto.OwmForecast;
import com.ssafy.bu0305.model.dto.WeatherResponse;
import com.ssafy.bu0305.util.TtlCache;


@Service
public class WeatherServiceImpl implements WeatherService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final String URL = "https://api.openweathermap.org/data/2.5/forecast"
            + "?lat={lat}&lon={lon}&units=metric&lang=kr&appid={key}";

    private final RestClient restClient;
    private final EnjoyTripProperties props;
    private final RequestBudget budget;
    private final TtlCache<String, WeatherResponse> cache = new TtlCache<>(Duration.ofMinutes(30), 500);

    @Autowired
    public WeatherServiceImpl(RestClient restClient, EnjoyTripProperties props, RequestBudget budget) {
        this.restClient = restClient;
        this.props = props;
        this.budget = budget;
    }

    @Override
    public WeatherResponse forecast(double lat, double lng) {
        if (!(lat >= 32 && lat <= 40 && lng >= 123 && lng <= 133)) {
            throw ApiException.badRequest("한국 범위 안의 좌표를 입력해 주세요.");
        }
        String key = props.api().openweatherKey();
        if (key == null || key.isBlank()) {
            // ENJOYTRIP_MOCK=true 이면 발표·시연용 샘플 날씨, 아니면 안내 문구만
            return props.api().mock() ? mockWeather() : WeatherResponse.unavailable("지금은 날씨를 볼 수 없어요.");
        }
        // 좌표를 소수 2자리로 맞춰 근처 관광지끼리 캐시를 공유한다
        return cache.get(String.format("%.2f,%.2f", lat, lng), () -> summarize(fetch(lat, lng, key)));
    }

    /** 시연용 샘플 5일 날씨 (오늘부터) : 응답의 message 로 화면에 "샘플 데이터" 표시 */
    static WeatherResponse mockWeather() {
        String[][] pattern = { { "01d", "맑음", "3", "-4", "0" }, { "02d", "구름 조금", "5", "-2", "10" },
                { "13d", "눈", "1", "-6", "70" }, { "04d", "흐림", "4", "-3", "20" }, { "01d", "맑음", "6", "-1", "0" } };
        LocalDate today = LocalDate.now(SEOUL);
        List<DailyWeather> days = new ArrayList<>();
        for (int i = 0; i < pattern.length; i++) {
            String[] p = pattern[i];
            days.add(new DailyWeather(today.plusDays(i), Integer.parseInt(p[3]), Integer.parseInt(p[2]),
                    Integer.parseInt(p[4]), p[0], p[1]));
        }
        return new WeatherResponse(true, "예시 날씨", days);
    }

    private OwmForecast fetch(double lat, double lng, String key) {
        if (!budget.tryAcquire(Quota.day("weather-global", "", 900))) {
            throw ApiException.tooManyRequests("오늘의 날씨 조회 한도를 다 썼어요. 내일 다시 시도해 주세요.");
        }
        try {
            OwmForecast res = restClient.get().uri(URL, lat, lng, key).retrieve().body(OwmForecast.class);
            if (res == null || res.list() == null) {
                throw new ExternalApiException("날씨 정보를 잠시 불러올 수 없어요.");
            }
            return res;
        } catch (RestClientException e) {
            throw new ExternalApiException("날씨 정보를 잠시 불러올 수 없어요.", e);
        }
    }

    /** 3시간 단위(UTC) → 한국 날짜별 최저/최고/강수확률/대표 아이콘 (순수 함수, 최대 5일) */
    static WeatherResponse summarize(OwmForecast forecast) {
        Map<LocalDate, List<Slot>> byDate = new TreeMap<>();
        for (OwmForecast.Item it : forecast.list()) {
            ZonedDateTime kst = LocalDateTime.parse(it.dtTxt().replace(' ', 'T')).atOffset(ZoneOffset.UTC)
                    .atZoneSameInstant(SEOUL);
            byDate.computeIfAbsent(kst.toLocalDate(), d -> new ArrayList<>()).add(new Slot(kst, it));
        }
        List<DailyWeather> days = new ArrayList<>();
        for (Map.Entry<LocalDate, List<Slot>> e : byDate.entrySet()) {
            if (days.size() >= 5) {
                break;
            }
            List<Slot> slots = e.getValue();
            double min = slots.stream().mapToDouble(s -> s.item.main().tempMin()).min().orElse(0);
            double max = slots.stream().mapToDouble(s -> s.item.main().tempMax()).max().orElse(0);
            double pop = slots.stream().mapToDouble(s -> s.item.pop()).max().orElse(0);
            // 대표 아이콘 : 현지 12시에 가장 가까운 항목
            Slot noon = slots.stream().min(Comparator.comparingInt(s -> Math.abs(s.time.getHour() - 12))).orElseThrow();
            OwmForecast.W w = noon.item.weather() == null || noon.item.weather().isEmpty() ? null : noon.item.weather().get(0);
            days.add(new DailyWeather(e.getKey(), (int) Math.round(min), (int) Math.round(max),
                    (int) Math.round(pop * 100), w == null ? "" : w.icon(), w == null ? "" : w.description()));
        }
        return WeatherResponse.of(days);
    }

    private record Slot(ZonedDateTime time, OwmForecast.Item item) {
    }
}
