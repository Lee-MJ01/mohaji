package com.ssafy.bu0305.ai.room;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.ai.prompt.Prompts;
import com.ssafy.bu0305.room.RoomAccess;
import com.ssafy.bu0305.room.TripRoomMapper;
import com.ssafy.bu0305.room.dto.ProposalBrief;
import com.ssafy.bu0305.room.dto.RoomAvailability;
import com.ssafy.bu0305.room.dto.RoomMember;
import com.ssafy.bu0305.room.dto.RoomTask;
import com.ssafy.bu0305.room.dto.RoomWish;
import com.ssafy.bu0305.room.dto.TripRoom;
import com.ssafy.bu0305.taste.RoomTasteService;

import lombok.extern.slf4j.Slf4j;

/**
 * 여행방 AI 브리핑: 방 상황을 500자 안으로 요약하고, AI가 먼저 건네는 짧은 인사를 만든다.
 * 개인 아이디·이메일은 절대 넣지 않고 이름과 취향 요약만 포함한다.
 */
@Slf4j
@Service
@Transactional(readOnly = true)
public class RoomBriefingService {

    static final int MAX_CONTEXT_LEN = 500;
    static final int MAX_GREETING_LEN = 500;

    private final RoomAccess access;
    private final TripRoomMapper roomMapper;
    private final RoomTasteService roomTasteService;
    private final Prompts prompts;
    private final AiProperties aiProps;
    @Nullable
    private final ChatClient chatClient;

    @Autowired
    public RoomBriefingService(RoomAccess access, TripRoomMapper roomMapper, RoomTasteService roomTasteService,
            Prompts prompts, AiProperties aiProps, @Autowired(required = false) @Nullable ChatClient chatClient) {
        this.access = access;
        this.roomMapper = roomMapper;
        this.roomTasteService = roomTasteService;
        this.prompts = prompts;
        this.aiProps = aiProps;
        this.chatClient = chatClient;
    }

    public record Briefing(String greeting, String contextNote) {
    }

    public void requireMember(String roomId, String userId) {
        access.requireMember(roomId, userId);
    }

    /** 멤버 확인 후 방 상황 요약(500자 이내)을 서버에서 다시 만든다 */
    public String buildContextNote(String roomId, String userId) {
        TripRoom room = access.requireMember(roomId, userId);
        return collect(room, userId).contextNote();
    }

    /** 여행방 진입 시 AI 첫 인사 + 방 상황 요약 */
    public Briefing briefing(String roomId, String userId) {
        TripRoom room = access.requireMember(roomId, userId);
        SnapshotSummary summary = collect(room, userId);
        String fallback = fallbackGreeting(room.getTitle(), summary.datePhrase(), summary.budgetPhrase(),
                summary.proposalCount());

        if (!aiProps.available() || chatClient == null) {
            return new Briefing(fallback, summary.contextNote());
        }
        try {
            String raw = chatClient.prompt()
                    .user(u -> u.text(prompts.roomBriefing()).param("context", summary.contextNote()))
                    .call().content();
            String cleaned = raw == null ? "" : raw.trim();
            if (!cleaned.isEmpty()) {
                return new Briefing(truncate(cleaned, MAX_GREETING_LEN), summary.contextNote());
            }
        } catch (Exception e) {
            log.warn("여행방 AI 브리핑 생성 실패, 규칙 문장으로 대체: {}", e.getClass().getSimpleName());
        }
        return new Briefing(fallback, summary.contextNote());
    }

    static String fallbackGreeting(String roomTitle, String datePhrase, String budgetPhrase, int proposalCount) {
        String title = roomTitle == null || roomTitle.isBlank() ? "여행" : roomTitle.trim();
        return title + " 방 상황을 봤어요 👀 " + datePhrase + ", " + budgetPhrase + ", 계획안 " + proposalCount
                + "개가 있어요. 어떤 느낌의 여행으로 계획안을 만들어 볼까요?";
    }

    private record SnapshotSummary(String contextNote, String datePhrase, String budgetPhrase, int proposalCount) {
    }

    /** 성향 요약 (이름·태그·갈리는 점만, 아이디 제외) */
    static String tasteNote(RoomTasteService.Summary taste) {
        if (taste == null || taste.members() == null || taste.members().isEmpty()) {
            return "";
        }
        List<String> memberParts = new ArrayList<>();
        for (RoomTasteService.Member m : taste.members()) {
            if (!m.done() || m.typeName() == null) {
                continue;
            }
            List<String> tags = m.tags() == null ? List.of()
                    : m.tags().stream().map(t -> t.startsWith("#") ? t.substring(1) : t).limit(2).toList();
            memberParts.add(m.userName() + "(" + (tags.isEmpty() ? m.typeName() : String.join("·", tags)) + ")");
        }
        if (memberParts.isEmpty()) {
            return "취향 테스트 미입력";
        }
        StringBuilder sb = new StringBuilder("성향: ").append(String.join(", ", memberParts));
        if (taste.group() != null && taste.group().axes() != null) {
            List<String> split = taste.group().axes().stream()
                    .filter(a -> "SPLIT".equals(a.state())).map(a -> a.left() + "·" + a.right()).toList();
            if (!split.isEmpty()) {
                sb.append(". 갈리는 점: ").append(String.join(", ", split));
            }
        }
        return sb.toString();
    }

    private SnapshotSummary collect(TripRoom room, String userId) {
        String roomId = room.getRoomId();
        List<RoomMember> members = roomMapper.listMembers(roomId);
        List<RoomAvailability> avails = roomMapper.listAvailability(roomId);
        List<ProposalBrief> proposals = roomMapper.listProposalBriefs(roomId);
        List<RoomTask> tasks = roomMapper.listTasks(roomId);
        List<RoomWish> wishes = roomMapper.listWishes(roomId, userId);
        RoomTasteService.Summary taste = roomTasteService.summary(roomId, userId);

        List<String> parts = new ArrayList<>();
        parts.add("방 이름: " + room.getTitle());

        // 멤버 (이름만, 아이디·이메일 제외)
        List<String> names = members.stream()
                .map(RoomMember::getUserName)
                .filter(n -> n != null && !n.isBlank())
                .limit(10)
                .toList();
        parts.add("멤버 " + members.size() + "명" + (names.isEmpty() ? "" : "(" + String.join(", ", names) + ")"));

        // 날짜
        String datePhrase = datePhrase(room, avails);
        parts.add(datePhrase);

        // 예산
        String budgetPhrase = room.getBudgetPerPerson() == null ? "예산 미정"
                : "1인 예산 " + formatWon(room.getBudgetPerPerson());
        parts.add(budgetPhrase);

        // 계획안
        int proposalCount = proposals == null ? 0 : proposals.size();
        if (proposalCount > 0) {
            String pSummary = proposals.stream()
                    .limit(4)
                    .map(p -> p.title() + "(" + p.dayCount() + "일·" + p.votes() + "표)")
                    .collect(Collectors.joining(", "));
            parts.add("계획안 " + proposalCount + "개: " + pSummary);
        } else {
            parts.add("계획안 0개");
        }

        // 남은 할 일 상위 3개
        List<String> undoneTasks = tasks == null ? List.of()
                : tasks.stream().filter(t -> !t.isDone()).map(RoomTask::getTitle).limit(3).toList();
        if (!undoneTasks.isEmpty()) {
            parts.add("남은 할 일: " + String.join(", ", undoneTasks));
        }

        // 찜 상위 5개 (좋아요순)
        List<String> topWishes = wishes == null ? List.of()
                : wishes.stream()
                        .sorted(Comparator.comparingInt(RoomWish::getLikeCount).reversed()
                                .thenComparingInt(RoomWish::getWishId))
                        .map(RoomWish::getTitle)
                        .limit(5)
                        .toList();
        if (!topWishes.isEmpty()) {
            parts.add("찜한 곳: " + String.join(", ", topWishes));
        }

        // 성향 요약 (이름·태그·갈림만)
        String tasteNote = tasteNote(taste);
        if (!tasteNote.isBlank()) {
            parts.add(tasteNote);
        }

        String contextNote = truncate(String.join(". ", parts), MAX_CONTEXT_LEN);
        return new SnapshotSummary(contextNote, datePhrase, budgetPhrase, proposalCount);
    }

    private String datePhrase(TripRoom room, List<RoomAvailability> avails) {
        if (room.getTripStart() != null && room.getTripEnd() != null) {
            return "여행 날짜 " + rangeText(room.getTripStart(), room.getTripEnd());
        }
        String best = bestDaysText(avails);
        if (room.getDateWindowStart() != null && room.getDateWindowEnd() != null) {
            String base = "날짜 후보 " + rangeText(room.getDateWindowStart(), room.getDateWindowEnd());
            return best.isEmpty() ? base : base + "(많이 되는 날 " + best + ")";
        }
        return best.isEmpty() ? "날짜 미정" : "날짜 미정(많이 되는 날 " + best + ")";
    }

    private String bestDaysText(List<RoomAvailability> avails) {
        if (avails == null || avails.isEmpty()) {
            return "";
        }
        Map<LocalDate, Integer> counts = new LinkedHashMap<>();
        for (RoomAvailability a : avails) {
            if (a.getDay() != null) {
                counts.merge(a.getDay(), 1, Integer::sum);
            }
        }
        return counts.entrySet().stream()
                .sorted(Comparator.<Map.Entry<LocalDate, Integer>>comparingInt(Map.Entry::getValue).reversed()
                        .thenComparing(Map.Entry::getKey))
                .limit(2)
                .map(e -> shortDate(e.getKey()) + " " + e.getValue() + "명")
                .collect(Collectors.joining(", "));
    }

    private static String rangeText(LocalDate start, LocalDate end) {
        if (start.equals(end)) {
            return shortDate(start);
        }
        return shortDate(start) + "~" + shortDate(end);
    }

    private static String shortDate(LocalDate d) {
        return d.getMonthValue() + "/" + d.getDayOfMonth();
    }

    private static String formatWon(int amount) {
        if (amount > 0 && amount % 10_000 == 0) {
            return String.format(Locale.KOREA, "%,d만 원", amount / 10_000);
        }
        return String.format(Locale.KOREA, "%,d원", amount);
    }

    static String truncate(String s, int maxCodePoints) {
        if (s == null) {
            return "";
        }
        if (s.codePointCount(0, s.length()) <= maxCodePoints) {
            return s;
        }
        return s.substring(0, s.offsetByCodePoints(0, maxCodePoints));
    }
}
