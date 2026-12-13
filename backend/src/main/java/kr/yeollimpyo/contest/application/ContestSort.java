package kr.yeollimpyo.contest.application;

import java.util.Arrays;
import kr.yeollimpyo.common.error.BadRequestException;

/**
 * 목록 정렬(CT-02). 마감 임박순이 기본, 상금순은 상금 모름을 뒤로.
 * CLOSED는 지난 공모전 목록(CT-09) 전용: 최근에 마감된 것부터. 사용자가 고르는 값이 아니다.
 */
public enum ContestSort {
    DEADLINE, LATEST, PRIZE, CLOSED;

    public static ContestSort parse(String value) {
        if (value == null || value.isBlank()) return DEADLINE;
        return Arrays.stream(new ContestSort[] {DEADLINE, LATEST, PRIZE})
                .filter(s -> s.name().equalsIgnoreCase(value))
                .findFirst()
                .orElseThrow(() -> new BadRequestException("sort는 deadline, latest, prize 중 하나여야 합니다."));
    }
}
