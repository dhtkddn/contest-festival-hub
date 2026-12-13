package kr.yeollimpyo.importer.sheet;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import kr.yeollimpyo.contest.domain.ContestLinkKind;
import kr.yeollimpyo.contest.domain.HostType;
import kr.yeollimpyo.contest.domain.ParticipationType;
import kr.yeollimpyo.contest.domain.ProgressMode;
import kr.yeollimpyo.contest.domain.SchoolLevel;
import org.junit.jupiter.api.Test;

class ContestRowMapperTest {

    final ContestRowMapper mapper = new ContestRowMapper(new RegionMatcher(RegionMatcherTest.REGIONS));

    /** 시트의 실제 K0008 행을 줄인 것. 필요한 칸만 바꿔 쓴다. */
    static Map<String, String> row(Map<String, String> overrides) {
        Map<String, String> r = new HashMap<>();
        r.put("공모전 ID", "K0008");
        r.put("공모전명", "시험 공모전");
        r.put("접수 시작", "2026-12-01");
        r.put("접수 마감", "2026-12-31");
        r.put("마감 시각", "");
        r.put("신청 링크", "https://example.org/apply");
        r.put("링크 종류", "공식 신청");
        r.put("링크 확인일", "2026-12-13");
        r.put("분야 1", "AI·머신러닝");
        r.put("분야 2", "");
        r.put("분야 3", "");
        r.put("초등", "");
        r.put("중등", "");
        r.put("고등", "O");
        r.put("대학", "O");
        r.put("일반", "");
        r.put("최소 나이", "");
        r.put("최대 나이", "");
        r.put("지역 제한", "");
        r.put("소속 제한", "");
        r.put("참가 자격 (원문)", "누구나");
        r.put("참가 형태", "개인 또는 팀");
        r.put("팀 최소 인원", "2");
        r.put("팀 최대 인원", "4");
        r.put("선발 인원", "");
        r.put("진행 방식", "작품 제출");
        r.put("접수 방법", "온라인");
        r.put("총상금 (만 원)", "1200");
        r.put("부가 혜택", "");
        r.put("참가비", "무료");
        r.put("주최", "어느 기업");
        r.put("주관", "");
        r.put("주최 유형", "기업");
        r.put("비고", "공식 페이지 주소 확인 필요");
        r.put("보조 링크", "https://linkareer.com/activity/1");
        r.putAll(overrides);
        return r;
    }

    @Test
    void mapsCoreFields() {
        ContestRow c = mapper.map(row(Map.of()));

        assertThat(c.sheetId()).isEqualTo("K0008");
        assertThat(c.applyStart()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(c.applyEndDate()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(c.applyEndTime()).isNull(); // 23:59로 계산하는 것은 도메인 규칙(ADR-0002)
        assertThat(c.targets()).containsExactlyInAnyOrder(SchoolLevel.HIGH, SchoolLevel.UNIVERSITY);
        assertThat(c.participation()).containsExactlyInAnyOrder(ParticipationType.INDIVIDUAL, ParticipationType.TEAM);
        assertThat(c.teamMin()).isEqualTo(2);
        assertThat(c.teamMax()).isEqualTo(4);
        assertThat(c.progressMode()).isEqualTo(ProgressMode.SUBMISSION);
        assertThat(c.totalPrizeKrw()).isEqualTo(12_000_000L); // 만 원 단위 × 10,000
        assertThat(c.hostTypes()).containsExactly(HostType.COMPANY);
        assertThat(c.categoryNames()).containsExactly("AI·머신러닝");
        assertThat(c.internalNote()).isEqualTo("공식 페이지 주소 확인 필요");
        assertThat(c.sourceUrl()).isEqualTo("https://example.org/apply");
        assertThat(c.lastVerifiedOn()).isEqualTo(LocalDate.of(2026, 12, 13));
    }

    @Test
    void mapsPrimaryAndSecondaryLinks() {
        ContestRow c = mapper.map(row(Map.of()));

        assertThat(c.links()).containsExactly(
                new LinkRow("https://example.org/apply", ContestLinkKind.OFFICIAL_APPLY, true, LocalDate.of(2026, 12, 13)),
                new LinkRow("https://linkareer.com/activity/1", ContestLinkKind.OTHER, false, null));
    }

    @Test
    void unknownValuesBecomeNullNotGuesses() {
        ContestRow c = mapper.map(row(Map.of(
                "참가 형태", "미확인", "진행 방식", "미확인", "접수 방법", "미확인", "총상금 (만 원)", "", "접수 시작", "")));

        assertThat(c.participation()).isEmpty();
        assertThat(c.progressMode()).isNull();
        assertThat(c.applyMethod()).isNull();
        assertThat(c.totalPrizeKrw()).isNull();
        assertThat(c.applyStart()).isNull();
    }

    @Test
    void multiValueCellsFromTheRealSheet() {
        ContestRow tracks = mapper.map(row(Map.of("참가 형태", "개인 (Track 01), 기관 (Track 02)")));
        assertThat(tracks.participation())
                .containsExactlyInAnyOrder(ParticipationType.INDIVIDUAL, ParticipationType.ORGANIZATION);

        ContestRow group = mapper.map(row(Map.of("참가 형태", "단체 (개인 불가)")));
        assertThat(group.participation()).containsExactly(ParticipationType.ORGANIZATION);

        ContestRow cohost = mapper.map(row(Map.of("주최 유형", "정부·기업")));
        assertThat(cohost.hostTypes()).containsExactlyInAnyOrder(HostType.GOV, HostType.COMPANY);
    }

    @Test
    void regionRestrictionKeepsTextAndCodes() {
        ContestRow c = mapper.map(row(Map.of("지역 제한", "부산·경남")));

        assertThat(c.regionRestrictionText()).isEqualTo("부산·경남");
        assertThat(c.regionCodes()).containsExactly("26", "48");
    }

    @Test
    void affiliationRestrictionIsFlaggedWhenTextPresent() {
        ContestRow c = mapper.map(row(Map.of("소속 제한", "숭실대 재학생")));

        assertThat(c.affiliationRestricted()).isTrue();
        assertThat(c.affiliationText()).isEqualTo("숭실대 재학생");
    }

    @Test
    void unmappedEnumValueIsWarnedAndLeftEmpty() {
        ContestRow c = mapper.map(row(Map.of("주최 유형", "외계 기관")));

        assertThat(c.hostTypes()).isEmpty();
        assertThat(c.warnings()).anySatisfy(w -> assertThat(w).contains("주최 유형").contains("외계 기관"));
    }

    @Test
    void firstComeMentionIsReportedForAdminReview() {
        ContestRow c = mapper.map(row(Map.of("참가 자격 (원문)", "누구나 (선착순 1,000명)")));

        assertThat(c.warnings()).anySatisfy(w -> assertThat(w).contains("선착순"));
    }

    @Test
    void readsDeadlineTime() {
        ContestRow c = mapper.map(row(Map.of("마감 시각", "18:00")));

        assertThat(c.applyEndTime()).isEqualTo(LocalTime.of(18, 0));
    }

    @Test
    void keepsAllWarningsFromRegionMatching() {
        ContestRow c = mapper.map(row(Map.of("지역 제한", "충북 충주")));

        assertThat(c.regionCodes()).isEqualTo(List.of("43"));
        assertThat(c.warnings()).anySatisfy(w -> assertThat(w).contains("충주"));
    }
}
