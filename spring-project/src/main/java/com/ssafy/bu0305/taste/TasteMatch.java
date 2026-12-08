package com.ssafy.bu0305.taste;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 여행방 멤버들의 취향 궁합 계산 (순수 함수, AI 호출 없음).
 * 축 점수 범위는 -100 ~ 100, 두 사람 차이는 0 ~ 200 → 유사도 = 100 - |a - b| / 2.
 */
public final class TasteMatch {

    public static final int CONFLICT_DIFF = 120;

    private TasteMatch() {
    }

    public record MemberInput(String userId, String userName, TasteProfile profile) {
    }

    public record MemberTaste(String userId, String userName, String typeName, List<String> tags,
            Map<String, Integer> scores) {
    }

    public record Overall(Integer score, String level) {
    }

    public record Pair(String a, String b, int score) {
    }

    public record AxisInfo(String axis, String label, String lowName, String highName) {
    }

    public record AxisMeta(String key, String left, String right, String label) {
    }

    public record Result(List<MemberTaste> members, Overall overall, List<Pair> pairs, List<AxisInfo> conflicts,
            List<AxisInfo> agreements, List<String> tips, List<AxisMeta> axes) {
    }

    public static Result analyze(List<MemberInput> inputs) {
        List<MemberInput> safe = inputs == null ? List.of() : inputs;
        List<MemberTaste> members = new ArrayList<>();
        List<MemberInput> typed = new ArrayList<>();

        for (MemberInput in : safe) {
            if (in.profile() == null) {
                members.add(new MemberTaste(in.userId(), in.userName(), null, List.of(), null));
            } else {
                TasteProfile p = in.profile();
                members.add(new MemberTaste(in.userId(), in.userName(), p.typeName(),
                        p.tags() == null ? List.of() : p.tags(), p.scores()));
                typed.add(in);
            }
        }

        List<AxisMeta> axesMeta = axesMeta();
        if (typed.size() < 2) {
            return new Result(
                    members,
                    new Overall(null, "정보 부족"),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of("2명 이상 취향 테스트를 완료하면 우리 방 궁합과 조율 팁을 알려 드려요."),
                    axesMeta);
        }

        // 1. 쌍별 궁합 계산
        List<Pair> pairs = new ArrayList<>();
        Map<TasteAxis, Integer> maxDiffByAxis = new EnumMap<>(TasteAxis.class);
        for (TasteAxis axis : TasteAxis.values()) {
            maxDiffByAxis.put(axis, 0);
        }

        long pairSum = 0;
        for (int i = 0; i < typed.size(); i++) {
            for (int j = i + 1; j < typed.size(); j++) {
                MemberInput a = typed.get(i);
                MemberInput b = typed.get(j);
                double axisSimSum = 0.0;
                for (TasteAxis axis : TasteAxis.values()) {
                    int va = scoreOf(a.profile(), axis);
                    int vb = scoreOf(b.profile(), axis);
                    int diff = Math.abs(va - vb);
                    axisSimSum += 100.0 - (diff / 2.0);
                    if (diff > maxDiffByAxis.get(axis)) {
                        maxDiffByAxis.put(axis, diff);
                    }
                }
                int pairScore = (int) Math.round(axisSimSum / TasteAxis.values().length);
                pairs.add(new Pair(a.userName(), b.userName(), pairScore));
                pairSum += pairScore;
            }
        }

        int overallScore = (int) Math.round((double) pairSum / pairs.size());
        String level = overallScore >= 80 ? "찰떡" : overallScore >= 60 ? "잘 맞음" : "조율 필요";

        // 2. 갈리는 축 (어느 한 쌍이라도 120 이상 차이)
        List<TasteAxis> conflictAxes = new ArrayList<>();
        List<AxisInfo> conflicts = new ArrayList<>();
        for (TasteAxis axis : TasteAxis.values()) {
            if (maxDiffByAxis.get(axis) >= CONFLICT_DIFF) {
                conflictAxes.add(axis);
                conflicts.add(axisInfo(axis));
            }
        }

        // 3. 잘 맞는 축 (방 전체 표준편차가 가장 작은 2개)
        Map<TasteAxis, Double> stdDevs = new EnumMap<>(TasteAxis.class);
        Map<TasteAxis, Double> means = new EnumMap<>(TasteAxis.class);
        for (TasteAxis axis : TasteAxis.values()) {
            double mean = typed.stream().mapToInt(m -> scoreOf(m.profile(), axis)).average().orElse(0.0);
            double variance = typed.stream().mapToDouble(m -> {
                double d = scoreOf(m.profile(), axis) - mean;
                return d * d;
            }).average().orElse(0.0);
            means.put(axis, mean);
            stdDevs.put(axis, Math.sqrt(variance));
        }

        List<TasteAxis> agreementAxes = java.util.Arrays.stream(TasteAxis.values())
                .sorted(Comparator.comparingDouble((TasteAxis a) -> stdDevs.get(a))
                        .thenComparingInt(Enum::ordinal))
                .limit(2)
                .toList();
        List<AxisInfo> agreements = agreementAxes.stream().map(TasteMatch::axisInfo).toList();

        // 4. 규칙 기반 조율 팁 (최대 3문장)
        List<String> tips = buildTips(conflictAxes, agreementAxes, means);

        return new Result(members, new Overall(overallScore, level), pairs, conflicts, agreements, tips, axesMeta);
    }

    public static List<AxisMeta> axesMeta() {
        List<AxisMeta> list = new ArrayList<>();
        for (TasteAxis a : TasteAxis.values()) {
            list.add(new AxisMeta(a.key(), a.left(), a.right(), axisLabel(a)));
        }
        return list;
    }

    public static String axisLabel(TasteAxis axis) {
        return switch (axis) {
            case PACE -> "일정 속도";
            case ACTIVE -> "활동 강도";
            case NATURE -> "여행 배경";
            case FOOD -> "식도락 비중";
            case CULTURE -> "관심 테마";
            case BUDGET -> "소비 성향";
        };
    }

    /** AI 추천·브리핑용 짧은 한 줄 성향 요약 (개인 아이디·이메일 없이 이름·태그만) */
    public static String summarizeForContext(Result result) {
        if (result == null || result.members().isEmpty()) {
            return "";
        }
        List<String> memberParts = new ArrayList<>();
        for (MemberTaste m : result.members()) {
            if (m.typeName() == null) {
                continue;
            }
            List<String> cleanTags = m.tags() == null ? List.of()
                    : m.tags().stream().map(t -> t.startsWith("#") ? t.substring(1) : t).limit(2).toList();
            String desc = cleanTags.isEmpty() ? m.typeName() : String.join("·", cleanTags);
            memberParts.add(m.userName() + "(" + desc + ")");
        }
        if (memberParts.isEmpty()) {
            return "취향 테스트 미입력";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("성향: ").append(String.join(", ", memberParts));
        if (!result.conflicts().isEmpty()) {
            String diff = result.conflicts().stream().map(AxisInfo::label)
                    .collect(java.util.stream.Collectors.joining("·"));
            sb.append(". 갈리는 점: ").append(diff);
        } else if (!result.agreements().isEmpty()) {
            String same = result.agreements().stream().map(AxisInfo::label)
                    .collect(java.util.stream.Collectors.joining("·"));
            sb.append(". 잘 맞는 점: ").append(same);
        }
        return sb.toString();
    }

    private static AxisInfo axisInfo(TasteAxis axis) {
        return new AxisInfo(axis.key(), axisLabel(axis), axis.left(), axis.right());
    }

    private static int scoreOf(TasteProfile profile, TasteAxis axis) {
        if (profile == null || profile.scores() == null) {
            return 0;
        }
        return profile.scores().getOrDefault(axis.key(), 0);
    }

    private static List<String> buildTips(List<TasteAxis> conflicts, List<TasteAxis> agreements,
            Map<TasteAxis, Double> means) {
        List<String> tips = new ArrayList<>();
        for (TasteAxis c : conflicts) {
            if (tips.size() >= 2) {
                break;
            }
            tips.add(conflictTip(c));
        }
        for (TasteAxis a : agreements) {
            if (tips.size() >= 3) {
                break;
            }
            if (conflicts.contains(a)) {
                continue;
            }
            tips.add(agreementTip(a, means.getOrDefault(a, 0.0)));
        }
        if (tips.isEmpty()) {
            tips.add("서로 취향이 고르게 어우러져 있어 무난하게 일정을 맞출 수 있어요.");
        }
        return tips;
    }

    private static String conflictTip(TasteAxis axis) {
        return switch (axis) {
            case PACE -> "일정 속도가 갈려요. 오전은 함께, 오후엔 자유 시간을 두면 좋아요.";
            case ACTIVE -> "힐링과 액티비티 취향이 갈려요. 체험 일정 뒤에 쉬는 시간을 번갈아 넣어 보세요.";
            case NATURE -> "도시와 자연 취향이 달라요. 도심 숙소에 머물며 근교 자연을 다녀오는 코스가 좋아요.";
            case FOOD -> "먹거리 비중이 갈려요. 하루 한 끼는 맛집으로, 나머지는 가볍게 정해 보세요.";
            case CULTURE -> "트렌드와 역사·문화 취향이 갈려요. 핫플 골목과 역사 명소가 가까운 지역이 잘 맞아요.";
            case BUDGET -> "소비 성향이 조금 달라요. 숙소·식사 중 힘을 줄 곳을 미리 정해 두면 편해요.";
        };
    }

    private static String agreementTip(TasteAxis axis, double mean) {
        if (mean <= -20.0) {
            return switch (axis) {
                case PACE -> "다들 여유로운 일정을 좋아해요. 하루 2~3곳만 느긋하게 잡아 보세요.";
                case ACTIVE -> "편안한 힐링 취향이 잘 맞아요. 카페·전망 위주 코스가 어울려요.";
                case NATURE -> "도시 여행 취향이 잘 맞아요. 도심 명소와 골목 산책을 즐겨 보세요.";
                case FOOD -> "볼거리 위주 취향이 비슷해요. 명소 중심으로 동선을 짜 보세요.";
                case CULTURE -> "트렌디한 곳을 좋아하는 취향이 맞아요. 요즘 뜨는 장소를 담아 보세요.";
                case BUDGET -> "알뜰한 가성비 취향이 잘 맞아요. 부담 없는 맛집과 무료 명소를 섞어 보세요.";
            };
        }
        if (mean >= 20.0) {
            return switch (axis) {
                case PACE -> "다들 부지런히 다니는 편이라 알찬 동선이 잘 맞아요.";
                case ACTIVE -> "활동적인 취향이 잘 맞아요. 체험이나 액티비티를 꼭 넣어 보세요.";
                case NATURE -> "자연을 좋아하는 성향이 비슷해요. 바다·산·공원 위주 코스가 잘 맞아요.";
                case FOOD -> "다들 먹는 게 중요한 편이라 맛집 위주 동선이 잘 맞아요.";
                case CULTURE -> "역사·문화에 관심이 비슷해요. 박물관이나 고궁·유적지 코스가 잘 맞아요.";
                case BUDGET -> "여행엔 아낌없이 쓰는 편이라 좋은 숙소나 특별한 식사를 넣어 보세요.";
            };
        }
        return axisLabel(axis) + " 취향이 비슷해서 큰 고민 없이 동선을 맞출 수 있어요.";
    }

    /** 방 성향 응답 DTO 생성 도우미 */
    public static Map<String, Object> toResponse(Result r, Object region) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("members", r.members());
        out.put("overall", r.overall());
        out.put("pairs", r.pairs());
        out.put("conflicts", r.conflicts());
        out.put("agreements", r.agreements());
        out.put("tips", r.tips());
        out.put("axes", r.axes());
        out.put("region", region);
        return out;
    }
}
