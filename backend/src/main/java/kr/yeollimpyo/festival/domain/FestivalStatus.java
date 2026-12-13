package kr.yeollimpyo.festival.domain;

/** 축제 상태. 저장하지 않고 날짜로 계산한다(ADR-0002). */
public enum FestivalStatus {
    UPCOMING, ONGOING, ENDED
}
