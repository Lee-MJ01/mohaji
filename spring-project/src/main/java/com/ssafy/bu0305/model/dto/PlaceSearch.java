package com.ssafy.bu0305.model.dto;

import java.util.List;

import lombok.Data;

/** AI 장소 검색 조건. 구군·유형은 거르지 않고 순위로 써서, 조건을 푼 결과까지 한 번에 가져온다 */
@Data
public class PlaceSearch {
    /** 찾을 지역. 비면 전국 */
    private List<RegionKey> areas = List.of();
    /** true 면 같은 시도 전체에서 찾고 말한 구군을 앞에 둔다 */
    private boolean wide;
    /** 같은 뜻끼리 묶은 낱말. 한 낱말뿐인 묶음은 장소·동네 이름으로 보고 주소에서도 찾는다 */
    private List<List<String>> words = List.of();
    /** 첫 묶음이 찾는 것의 종류(카페, 글램핑)라서 다른 낱말보다 먼저 맞아야 한다 */
    private boolean kindFirst;
    /** 띄어쓰기를 뺀 이름 전체. 이름이 똑같은 곳을 앞에 둔다 */
    private String phrase;
    /** 앞에 둘 유형. onlyTypes 면 이 유형만 */
    private List<Integer> types = List.of();
    private boolean onlyTypes;
    /** 사용자가 유형을 말했으면 이름이 똑같은 곳보다 유형이 맞는 곳이 먼저다 */
    private boolean typeAsked;
    /** 한 지역에 몰리지 않게 구군별로(아니면 시도별로) perArea 곳씩 번갈아 고른다 */
    private boolean byGugun;
    private int perArea = 30;
    private int limit = 30;
}
