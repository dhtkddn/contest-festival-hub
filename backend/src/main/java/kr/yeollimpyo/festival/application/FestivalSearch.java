package kr.yeollimpyo.festival.application;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 축제 조건. 지도와 목록이 같은 값을 쓴다(FE-05).
 *
 * @param from 이날 이후에 하루라도 열리는 축제
 * @param to 이날까지 시작하는 축제. null이면 끝없이
 */
public record FestivalSearch(@Nullable String sido, @Nullable String sigungu, LocalDate from, @Nullable LocalDate to) {}
