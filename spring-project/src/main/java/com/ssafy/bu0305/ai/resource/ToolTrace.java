package com.ssafy.bu0305.ai.resource;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Supplier;

/** 요청 1건 동안의 Tool 실행 기록. LLM 이 Tool 을 병렬로 부를 수 있어 thread-safe */
public class ToolTrace {

    private final List<ToolCallRecord> records = new CopyOnWriteArrayList<>();
    private final AtomicInteger seq = new AtomicInteger();

    /** body 를 실행하며 시간·성공 여부·요약을 기록. 예외는 잡아서 실패로 기록하고 fallback 결과를 돌려준다 */
    public <T> T record(String tool, Map<String, Object> input, Supplier<T> body, Function<T, String> summarizer,
            Function<Exception, T> fallback) {
        int order = seq.incrementAndGet();
        long start = System.nanoTime();
        try {
            T result = body.get();
            String summary = summarizer == null ? "" : summarizer.apply(result);
            records.add(new ToolCallRecord(order, tool, input, true, summary, elapsedMs(start)));
            return result;
        } catch (Exception e) {
            String message = e.getMessage() == null ? "조회에 실패했어요" : e.getMessage();
            records.add(new ToolCallRecord(order, tool, input, false, message, elapsedMs(start)));
            return fallback.apply(e);
        }
    }

    public List<ToolCallRecord> records() {
        return List.copyOf(records);
    }

    /** 마지막 기록 (planner 가 ToolResource 를 만들 때 사용). 없으면 null */
    public ToolCallRecord last() {
        return records.isEmpty() ? null : records.get(records.size() - 1);
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
