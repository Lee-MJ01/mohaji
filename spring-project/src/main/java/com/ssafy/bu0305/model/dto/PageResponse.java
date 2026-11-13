package com.ssafy.bu0305.model.dto;

import java.util.List;

import lombok.Getter;

/** 목록 + 페이징 응답 (JSON: items, total, page, size, totalPages) */
@Getter
public class PageResponse<T> {
    private final List<T> items;
    private final int total;
    private final int page;
    private final int size;

    public PageResponse(List<T> items, int total, int page, int size) {
        this.items = items;
        this.total = total;
        this.page = page;
        this.size = size;
    }

    public int getTotalPages() {
        return size == 0 ? 0 : (total + size - 1) / size;
    }
}
