package com.ssafy.bu0305.util;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

/** 일출·일몰 계산 (sunrise equation, NOAA 근사). 오차 ±2분. 한국 위도에서는 극야·백야가 없어 따로 처리하지 않는다 */
public final class SunTimeCalculator {

    public record SunTimes(LocalTime sunrise, LocalTime sunset, Duration dayLength) {
    }

    private SunTimeCalculator() {
    }

    public static SunTimes calc(double lat, double lng, LocalDate date, ZoneId zone) {
        double jd = date.toEpochDay() + 2440588.0;               // 그날 정오(UT)의 율리우스일
        double n = jd - 2451545.0 + 0.0008;
        double jStar = n - lng / 360.0;                           // 동경을 + 로
        double m = (357.5291 + 0.98560028 * jStar) % 360;
        double mr = Math.toRadians(m);
        double c = 1.9148 * Math.sin(mr) + 0.0200 * Math.sin(2 * mr) + 0.0003 * Math.sin(3 * mr);
        double lambda = Math.toRadians((m + c + 180 + 102.9372) % 360);
        double jTransit = 2451545.0 + jStar + 0.0053 * Math.sin(mr) - 0.0069 * Math.sin(2 * lambda);
        double sinDec = Math.sin(lambda) * Math.sin(Math.toRadians(23.4397));
        double cosDec = Math.cos(Math.asin(sinDec));
        double latR = Math.toRadians(lat);
        double cosW = (Math.sin(Math.toRadians(-0.833)) - Math.sin(latR) * sinDec) / (Math.cos(latR) * cosDec);
        double w = Math.toDegrees(Math.acos(cosW));
        Instant rise = julianToInstant(jTransit - w / 360.0);
        Instant set = julianToInstant(jTransit + w / 360.0);
        return new SunTimes(LocalTime.ofInstant(rise, zone).withSecond(0).withNano(0),
                LocalTime.ofInstant(set, zone).withSecond(0).withNano(0),
                Duration.between(rise, set));
    }

    private static Instant julianToInstant(double jd) {
        return Instant.ofEpochMilli(Math.round((jd - 2440587.5) * 86_400_000L));
    }
}
