package com.ssafy.bu0305.taste;

import java.util.EnumMap;
import java.util.Map;
import java.util.regex.Pattern;

import com.ssafy.bu0305.model.dto.Attraction;

/**
 * 관광지 한 곳이 취향 축의 어느 쪽에 가까운지 (-1·0·+1). 관광지 데이터에 분류가 유형(contentTypeId)뿐이라
 * 유형 + 이름 낱말로 어림한다. 여유↔빡빡·가성비↔플렉스는 장소로 가르기 어려워 쓰지 않는다 (일정 조언에만).
 * 음식점은 먹방 축만 본다 (가게 이름의 "바다" 같은 낱말은 자연이 아니다). 구경 쪽 취향은 볼거리에 점수를 주는 대신
 * 추천에 넣는 음식점 수를 줄이는 것으로 반영한다 (RoomTasteService).
 */
public final class TasteFeatures {

    static final int TOUR = 12, CULTURE_FACILITY = 14, LEPORTS = 28, SHOPPING = 38, FOOD = 39;

    private static final Pattern NATURE = Pattern.compile(
            "해변|해수욕장|오름|폭포|계곡|호수|수목원|휴양림|숲|해안|섬|생태|습지|자연|국립공원|도립공원|군립공원|정원|산림|봉$|바다|저수지|갯벌|동굴");
    /** 이름 속 "○○산". 도시 이름(부산·울산…)과 문화유산의 "유산"은 산이 아니다 */
    private static final Pattern MOUNTAIN = Pattern.compile(
            "(?<![가-힣])(?!(?:부산|동부산|울산|군산|마산|익산|논산|서산|경산|양산|오산|아산|천안아산|괴산|예산|금산|안산|일산|용산|가산|[가-힣]*(?:문화|국가|세계|무형)유산)(?:[\\s(]|$))[가-힣]+산(?:[\\s(]|$)");
    private static final Pattern CITY = Pattern.compile("거리|타워|시장|몰|백화점|야경|루프탑|아울렛|광장|전망대|스카이");
    private static final Pattern HISTORY = Pattern.compile(
            "궁$|궁\\s|사찰|향교|서원|박물관|유적|성곽|산성|한옥|고택|민속|역사|왕릉|기념관|읍성|문화재|사지|[가-힣]{1,}사$|[가-힣]{1,}사\\s|전통");
    private static final Pattern TREND = Pattern.compile("카페|팝업|핫플|루프탑|복합문화|아울렛|갤러리|스튜디오|브루어리");
    private static final Pattern ACTIVE = Pattern.compile("서핑|패러|짚라인|집라인|래프팅|카약|트레킹|등산|레일바이크|스키|자전거|ATV|요트|번지|클라이밍|승마");
    private static final Pattern REST = Pattern.compile("스파|온천|찜질|사우나|힐링|족욕|템플스테이|해수탕");

    private TasteFeatures() {
    }

    public static Map<TasteAxis, Integer> of(Attraction a) {
        Map<TasteAxis, Integer> f = new EnumMap<>(TasteAxis.class);
        String t = a.getTitle() == null ? "" : a.getTitle().trim();
        int type = a.getContentTypeId() == null ? 0 : a.getContentTypeId();

        if (type == FOOD) {
            f.put(TasteAxis.FOOD, 1);
            return f;
        }
        if (type == LEPORTS || ACTIVE.matcher(t).find()) {
            f.put(TasteAxis.ACTIVE, 1);
        } else if (REST.matcher(t).find()) {
            f.put(TasteAxis.ACTIVE, -1);
        }
        // 쇼핑은 자연으로 보지 않는다: 이름의 "산·섬·숲"은 거의 지점·브랜드(신세계부산, 한섬, 서울숲역점)다
        if (type != SHOPPING && (NATURE.matcher(t).find() || MOUNTAIN.matcher(t).find())) {
            f.put(TasteAxis.NATURE, 1);
        } else if (type == SHOPPING || CITY.matcher(t).find()) {
            f.put(TasteAxis.NATURE, -1);
        }
        if (type == CULTURE_FACILITY || HISTORY.matcher(t).find()) {
            f.put(TasteAxis.CULTURE, 1);
        } else if (type == SHOPPING || TREND.matcher(t).find()) {
            f.put(TasteAxis.CULTURE, -1);
        }
        return f;
    }
}
