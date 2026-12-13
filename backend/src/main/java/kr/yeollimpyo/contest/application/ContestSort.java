package kr.yeollimpyo.contest.application;

import java.util.Arrays;
import kr.yeollimpyo.common.error.BadRequestException;

/** 목록 정렬(CT-02). 마감 임박순이 기본, 상금순은 상금 모름을 뒤로. */
public enum ContestSort {
    DEADLINE, LATEST, PRIZE;

    public static ContestSort parse(String value) {
        if (value == null || value.isBlank()) return DEADLINE;
        return Arrays.stream(values())
                .filter(s -> s.name().equalsIgnoreCase(value))
                .findFirst()
                .orElseThrow(() -> new BadRequestException("sort는 deadline, latest, prize 중 하나여야 합니다."));
    }
}
