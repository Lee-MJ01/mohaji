package com.ssafy.bu0305.model.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** OpenWeatherMap 5 day / 3 hour forecast 응답 중 필요한 부분만 (외부 응답 매핑용) */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OwmForecast(List<Item> list) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Item(@JsonProperty("dt_txt") String dtTxt, Main main, List<W> weather, double pop) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Main(@JsonProperty("temp_min") double tempMin, @JsonProperty("temp_max") double tempMax) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record W(String icon, String description) {
    }
}
