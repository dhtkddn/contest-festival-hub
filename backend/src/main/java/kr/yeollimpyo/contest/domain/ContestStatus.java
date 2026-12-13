package kr.yeollimpyo.contest.domain;

/** 접수 상태. 저장하지 않고 ContestPeriod가 계산한다(ADR-0002). */
public enum ContestStatus {
    UPCOMING, OPEN, CLOSED
}
