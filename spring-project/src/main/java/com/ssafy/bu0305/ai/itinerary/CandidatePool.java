package com.ssafy.bu0305.ai.itinerary;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.ssafy.bu0305.model.dto.Board;
import com.ssafy.bu0305.model.dto.Hotplace;
import com.ssafy.bu0305.model.dto.News;

/** 일정 후보 자료 묶음. notes 는 가져오지 못한 자료를 사용자에게 알릴 문구("~요"). */
public record CandidatePool(List<Candidate> attractions, List<Hotplace> hotplaces, List<Board> reviews,
        Map<LocalDate, ItineraryDraft.Weather> weather, List<News> news, List<String> notes) {

    public record Candidate(int attractionNo, String name, int contentTypeId, double lat, double lng,
            Integer gugunCode, String addr, int popularity) {
    }
}
