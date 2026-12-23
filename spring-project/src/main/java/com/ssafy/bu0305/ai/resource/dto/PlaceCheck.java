package com.ssafy.bu0305.ai.resource.dto;

import java.util.List;

/** 이름으로 확인한 결과 : 자료에 있는 곳과 없는 이름 */
public record PlaceCheck(List<AttractionInfo> found, List<String> notFound) {
}
