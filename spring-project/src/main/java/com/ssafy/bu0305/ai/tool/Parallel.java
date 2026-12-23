package com.ssafy.bu0305.ai.tool;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import lombok.extern.slf4j.Slf4j;

/** 외부 조회를 나란히 하고 정해진 시각까지만 기다린다. 늦은 조회는 끊지 않는다 : 결과가 서비스 캐시에 남아 다음 질문이 빨라진다 */
@Slf4j
final class Parallel {

    private static final ExecutorService POOL = Executors.newVirtualThreadPerTaskExecutor();

    private Parallel() {
    }

    static <T> Future<T> start(Callable<T> job) {
        return POOL.submit(job);
    }

    /** 지금부터 ms 뒤의 기한 (await 에 넘긴다) */
    static long deadline(long ms) {
        return System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(ms);
    }

    /** 실패하거나 기한을 넘기면 null */
    static <T> T await(Future<T> f, long deadline) {
        try {
            return f.get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
        } catch (TimeoutException e) {
            log.warn("도구 조회가 늦어 결과 없이 답해요");
        } catch (ExecutionException e) {
            log.warn("도구 조회 실패: {}", e.getCause().getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return null;
    }
}
