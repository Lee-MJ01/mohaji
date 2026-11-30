package com.ssafy.bu0305.ai.itinerary;

/** 일정 만드는 과정을 사용자에게 한 줄씩 알리는 수신자 */
@FunctionalInterface
public interface StepListener {

    void step(String text);
}
