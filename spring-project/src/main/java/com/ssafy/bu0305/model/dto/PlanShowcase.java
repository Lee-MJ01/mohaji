package com.ssafy.bu0305.model.dto;

import java.time.LocalDate;
import java.util.List;

/** 홈 카드에 필요한 공개 정보만 내보낸다. */
public record PlanShowcase(List<Card> featured, List<Card> popular) {
    public record Card(int planId, String title, LocalDate startDate, LocalDate endDate, String thumbnail,
            String sidoName, int itemCount, int likeCount, boolean featured, String featuredNote) {
        public static Card of(Plan plan) {
            return new Card(plan.getPlanId(), plan.getTitle(), plan.getStartDate(), plan.getEndDate(),
                    plan.getThumbnail(), plan.getSidoName(), plan.getItemCount(), plan.getLikeCount(),
                    plan.isFeatured(), plan.getFeaturedNote());
        }
    }
}
