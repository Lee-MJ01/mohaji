package com.ssafy.bu0305.model.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.bu0305.model.service.PopularRegionService.Counts;

@Mapper
public interface RegionInterestMapper {
    record Totals(int sidoCode, String name, long plan, long ai, long search, long view) {
        public Counts counts() {
            return new Counts(plan, ai, search, view);
        }
    }

    int insert(@Param("sidoCode") int sidoCode, @Param("gugunCode") Integer gugunCode, @Param("source") String source);

    List<Totals> selectTotals(int days);

    int deleteExpired();
}
