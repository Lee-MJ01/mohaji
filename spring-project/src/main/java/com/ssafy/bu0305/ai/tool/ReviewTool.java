package com.ssafy.bu0305.ai.tool;

import java.util.List;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.resource.dto.ReviewInfo;
import com.ssafy.bu0305.model.dto.BoardSearch;
import com.ssafy.bu0305.model.service.BoardService;

import lombok.RequiredArgsConstructor;

/** 여행 후기 Tool : 공유게시판 글을 키워드로, 조회수 높은 순 상위 5건 */
@Component
@RequiredArgsConstructor
public class ReviewTool {

    static final int LIMIT = 5;

    private final BoardService boardService;

    @Tool(name = "searchReviews", description = "공유게시판의 여행 후기를 제목 키워드로 찾아 조회수 높은 순 상위 5건을 돌려준다. 제목과 앞부분 내용만 있다.")
    public List<ReviewInfo> searchReviews(
            @ToolParam(description = "후기 제목 키워드. 예: 강릉, 제주 맛집") String keyword,
            ToolContext ctx) {
        AiToolSupport.step(ctx, "여행 후기를 살펴보는 중이에요");
        return AiToolSupport.trace(ctx).record("searchReviews", AiToolSupport.args("keyword", keyword),
                () -> {
                    BoardSearch cond = new BoardSearch();
                    cond.setKeyword(keyword == null || keyword.isBlank() ? null : keyword.trim());
                    cond.setSort("views");
                    cond.setSize(LIMIT);
                    return boardService.list(cond).getItems().stream().limit(LIMIT).map(ReviewInfo::from).toList();
                },
                list -> list.size() + "건",
                e -> List.of());
    }
}
