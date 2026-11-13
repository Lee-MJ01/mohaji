package com.ssafy.bu0305.model.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.SearchCondition;
import com.ssafy.bu0305.model.mapper.AttractionMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AttractionServiceImpl implements AttractionService {

    private static final int MAX_SIZE = 50;

    private final AttractionMapper attractionMapper;

    @Override
    public PageResponse<Attraction> search(SearchCondition cond) {
        // 페이지 값 보정
        cond.setPage(Math.max(cond.getPage(), 1));
        cond.setSize(Math.min(Math.max(cond.getSize(), 1), MAX_SIZE));

        // 키워드 : 공백 제거, LIKE 와일드카드(%, _)는 일반 문자로 검색
        String keyword = cond.getKeyword() == null ? "" : cond.getKeyword().trim();
        cond.setKeyword(keyword.isEmpty() ? null
                : keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"));

        // 구군은 시도와 함께일 때만 의미가 있다
        if (cond.getSidoCode() == null) {
            cond.setGugunCode(null);
        }

        int total = attractionMapper.count(cond);
        List<Attraction> items = total == 0 ? List.of() : attractionMapper.selectList(cond);
        return new PageResponse<>(items, total, cond.getPage(), cond.getSize());
    }

    @Override
    public Attraction getAttraction(int no) {
        Attraction attraction = attractionMapper.selectByNo(no);
        if (attraction == null) {
            throw ApiException.notFound("해당 관광지를 찾을 수 없어요.");
        }
        return attraction;
    }

    @Override
    public List<Attraction> getRecommendations(int size) {
        return attractionMapper.selectRandom(Math.min(Math.max(size, 1), 20));
    }
}
