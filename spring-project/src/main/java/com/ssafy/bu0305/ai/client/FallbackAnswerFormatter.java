package com.ssafy.bu0305.ai.client;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.resource.ToolResource;
import com.ssafy.bu0305.ai.resource.ToolResources;
import com.ssafy.bu0305.ai.resource.dto.AttractionInfo;
import com.ssafy.bu0305.ai.resource.dto.ChargerSummary;
import com.ssafy.bu0305.ai.resource.dto.MemberProfile;
import com.ssafy.bu0305.ai.resource.dto.NearbyPlaces;
import com.ssafy.bu0305.ai.resource.dto.NewsInfo;
import com.ssafy.bu0305.ai.resource.dto.PlanSummary;
import com.ssafy.bu0305.ai.resource.dto.WeatherInfo;

/** LLM 을 못 쓸 때 Tool 결과를 줄글로 정리 (템플릿 답변) */
@Component
public class FallbackAnswerFormatter {

    public String format(ToolResources resources, List<String> skipped) {
        List<String> lines = new ArrayList<>();
        for (ToolResource r : resources.items()) {
            lines.add(line(r));
        }
        if (!skipped.isEmpty()) {
            lines.add("");
            lines.add("호출하지 않은 단계");
            skipped.forEach(s -> lines.add("- " + s));
        }
        return String.join("\n", lines);
    }

    private String line(ToolResource r) {
        if (!r.success()) {
            return "- " + label(r.tool()) + " : 조회하지 못했어요 (" + r.message() + ")";
        }
        Object d = r.data();
        if (d instanceof MemberProfile p) {
            return "- 내 관심 지역 : " + (p.sidoName() == null ? "설정되지 않았어요"
                    : p.sidoName() + (p.gugunName() == null ? "" : " " + p.gugunName()));
        }
        if (d instanceof WeatherInfo w) {
            if (!w.available()) {
                return "- 날씨 : " + w.message();
            }
            String days = w.days().stream()
                    .map(x -> x.date().toString().substring(5) + " " + x.min() + "~" + x.max() + "℃ " + x.description())
                    .collect(Collectors.joining(", "));
            return "- 날씨(첫 관광지 기준) : " + days;
        }
        if (d instanceof ChargerSummary c) {
            String names = c.top().stream().limit(3).map(ChargerSummary.Station::name)
                    .collect(Collectors.joining(", "));
            return "- 전기차 충전소 " + c.stationCount() + "곳(사용 가능 " + c.availableStations() + "곳)"
                    + (names.isEmpty() ? "" : " : " + names);
        }
        if (d instanceof NearbyPlaces n) {
            return "- 주변 장소 : 관광지 " + joinTitles(n.attractions().stream().map(AttractionInfo::title).toList())
                    + " / 핫플 " + joinTitles(n.hotplaces().stream().map(NearbyPlaces.HotplaceBrief::title).toList());
        }
        if (d instanceof List<?> list) {
            return listLine(r.tool(), list);
        }
        return "- " + label(r.tool()) + " : " + r.message();
    }

    private String listLine(String tool, List<?> list) {
        if (list.isEmpty()) {
            return "- " + label(tool) + " : 결과가 없어요";
        }
        List<String> names = new ArrayList<>();
        for (Object o : list) {
            if (o instanceof AttractionInfo a) {
                names.add(a.title());
            } else if (o instanceof NewsInfo n) {
                names.add(n.title());
            } else if (o instanceof PlanSummary p) {
                names.add(p.title());
            }
        }
        String unit = "searchTravelNews".equals(tool) ? "건" : "searchAttractions".equals(tool) ? "곳" : "개";
        return "- " + label(tool) + " " + list.size() + unit + " : " + joinTitles(names);
    }

    private static String joinTitles(List<String> titles) {
        return titles.isEmpty() ? "없음" : String.join(", ", titles);
    }

    private static String label(String tool) {
        return switch (tool) {
            case "getMyProfile" -> "내 관심 지역";
            case "getMyPlans" -> "내 여행 계획";
            case "searchAttractions" -> "관광지";
            case "getNearbyPlaces" -> "주변 장소";
            case "getWeatherForecast" -> "날씨";
            case "findEvChargers" -> "전기차 충전소";
            case "searchTravelNews" -> "여행 뉴스";
            default -> tool;
        };
    }
}
