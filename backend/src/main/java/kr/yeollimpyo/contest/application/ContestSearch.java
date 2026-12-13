package kr.yeollimpyo.contest.application;

import java.util.List;
import java.util.Set;
import kr.yeollimpyo.contest.domain.ContestStatus;
import kr.yeollimpyo.contest.domain.HostType;
import kr.yeollimpyo.contest.domain.ParticipationType;
import kr.yeollimpyo.contest.domain.ProgressMode;
import kr.yeollimpyo.contest.domain.SchoolLevel;

/**
 * 목록 필터(CT-03, CT-04). 빈 목록·null은 "조건 없음". 서로 다른 필터는 AND, 한 필터 안의 여러 값은 OR.
 *
 * @param categoryIds 대분류를 넣으면 그 아래 소분류까지 포함한다
 * @param age 나이 범위가 이 나이를 포함하거나 범위를 모르는 공모전
 * @param statuses OPEN, UPCOMING 중 하나 이상(마감 목록은 따로)
 */
public record ContestSearch(
        List<SchoolLevel> levels,
        List<Long> categoryIds,
        List<ParticipationType> participation,
        List<ProgressMode> modes,
        List<HostType> hostTypes,
        boolean noRegionLimit,
        Integer age,
        String q,
        Set<ContestStatus> statuses) {

    public ContestSearch {
        levels = levels == null ? List.of() : List.copyOf(levels);
        categoryIds = categoryIds == null ? List.of() : List.copyOf(categoryIds);
        participation = participation == null ? List.of() : List.copyOf(participation);
        modes = modes == null ? List.of() : List.copyOf(modes);
        hostTypes = hostTypes == null ? List.of() : List.copyOf(hostTypes);
        q = q == null || q.isBlank() ? null : q.strip();
        statuses = statuses == null || statuses.isEmpty()
                ? Set.of(ContestStatus.OPEN, ContestStatus.UPCOMING)
                : Set.copyOf(statuses);
    }
}
