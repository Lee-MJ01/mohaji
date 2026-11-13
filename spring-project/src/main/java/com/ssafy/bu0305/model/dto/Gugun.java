package com.ssafy.bu0305.model.dto;

import lombok.Data;

/** gugun_code 는 시도마다 1부터 반복되므로 항상 sidoCode 와 함께 사용한다 */
@Data
public class Gugun {
    private int sidoCode;
    private int gugunCode;
    private String gugunName;
}
