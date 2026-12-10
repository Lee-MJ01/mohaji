package com.ssafy.bu0305.external;

import java.util.List;
import com.ssafy.bu0305.model.dto.News;

public record CrawlSnapshot(List<Observation> observations, int feeds, int failedFeeds, int regionCount) {

    public CrawlSnapshot {
        observations = List.copyOf(observations);
    }

    public record Observation(int regionCode, String regionName, News news) { }
}
