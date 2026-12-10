package com.ssafy.bu0305.batch.dao;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.bu0305.batch.domain.BriefingArticle;
import com.ssafy.bu0305.batch.domain.BriefingListing;
import com.ssafy.bu0305.batch.domain.BriefingRegion;
import com.ssafy.bu0305.batch.domain.DailyBriefing;

@Mapper
public interface BriefingMapper {

    void insertHeader(@Param("date") LocalDate date, @Param("instanceId") long instanceId,
                      @Param("cutoff") LocalDateTime cutoff);
    DailyBriefing findByDate(@Param("date") LocalDate date);
    void insertArticles(@Param("articles") List<BriefingArticle> articles);
    void markCollected(@Param("id") long id, @Param("at") LocalDateTime at, @Param("feeds") int feeds,
                       @Param("failed") int failed, @Param("fetched") int fetched);
    List<BriefingArticle> findCandidates(@Param("id") long id);
    List<BriefingArticle> findRanked(@Param("id") long id);
    List<BriefingRegion> findRegions(@Param("id") long id);
    void resetRanks(@Param("id") long id);
    void rankArticle(BriefingArticle article);
    void insertRegion(BriefingRegion region);
    void setArticleCount(@Param("id") long id, @Param("count") int count);
    int finishRegion(BriefingRegion region);
    void markRendered(@Param("id") long id, @Param("name") String name, @Param("sha") String sha,
                      @Param("at") LocalDateTime at);
    int countListings();
    List<BriefingListing> list(@Param("offset") long offset, @Param("size") int size);
    BriefingListing findListing(@Param("id") long id);
}
