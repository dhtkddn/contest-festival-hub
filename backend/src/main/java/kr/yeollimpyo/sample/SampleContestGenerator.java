package kr.yeollimpyo.sample;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import kr.yeollimpyo.contest.domain.ContestLinkKind;
import kr.yeollimpyo.contest.domain.HostType;
import kr.yeollimpyo.contest.domain.ParticipationType;
import kr.yeollimpyo.contest.domain.ProgressMode;
import kr.yeollimpyo.contest.domain.SchoolLevel;
import kr.yeollimpyo.importer.sheet.ContestRow;
import kr.yeollimpyo.importer.sheet.LinkRow;

/**
 * 화면과 필터 확인용 견본 공모전. 이름과 주최에 "[견본]"을 붙여 실제 공고와 헷갈리지 않게 한다.
 * 같은 seed면 같은 데이터가 나와 스크린샷 비교 테스트에 쓸 수 있다.
 * 값의 분포(마감일 범위, 비율)는 화면 확인용으로 정한 것이고 실제 통계가 아니다.
 */
public class SampleContestGenerator {

    private static final String[] TOPICS = {
        "청소년 과학 탐구", "지역 문제 해결 아이디어", "환경 사진", "독서 감상문", "AI 서비스 기획", "캐릭터 디자인",
        "단편 영상", "창업 아이디어", "공공데이터 활용", "동요 작곡", "안전 표어", "웹툰", "발명 아이디어", "정책 제안"
    };
    private static final String[] HOSTS = {"가람재단", "누리시", "다온전자", "라온대학교", "마루협회", "바다문화원"};
    private static final HostType[] HOST_TYPES = HostType.values();
    private static final ProgressMode[] MODES = ProgressMode.values();
    private static final SchoolLevel[] LEVELS = SchoolLevel.values();

    private final Clock clock;
    private final List<String> categoryNames;
    private final List<String> regionCodes;

    public SampleContestGenerator(Clock clock, List<String> categoryNames, List<String> regionCodes) {
        this.clock = clock;
        this.categoryNames = List.copyOf(categoryNames);
        this.regionCodes = List.copyOf(regionCodes);
    }

    public List<ContestRow> generate(int count, long seed) {
        Random random = new Random(seed);
        LocalDate today = LocalDate.now(clock);
        List<ContestRow> rows = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            rows.add(one(i, random, today));
        }
        return rows;
    }

    private ContestRow one(int i, Random r, LocalDate today) {
        // 경계 사례를 반드시 포함: 첫 몇 건은 지난 마감, 오늘 마감, 접수 예정으로 고정한다.
        int endOffset = switch (i) {
            case 0 -> -1;
            case 1 -> 0;
            case 2 -> 60;
            default -> r.nextInt(121) - 30; // -30 ~ +90일
        };
        LocalDate end = today.plusDays(endOffset);
        LocalDate start = switch (i) {
            case 2 -> today.plusDays(10); // 접수 예정
            default -> r.nextInt(5) == 0 ? null : end.minusDays(14 + r.nextInt(30));
        };
        if (start != null && start.isAfter(end)) start = end;

        Set<SchoolLevel> targets = EnumSet.noneOf(SchoolLevel.class);
        targets.add(LEVELS[i % LEVELS.length]); // 학교급이 고르게 나오게
        if (r.nextInt(3) == 0) targets.add(LEVELS[r.nextInt(LEVELS.length)]);

        Set<ParticipationType> participation = switch (r.nextInt(4)) {
            case 0 -> EnumSet.of(ParticipationType.INDIVIDUAL);
            case 1 -> EnumSet.of(ParticipationType.TEAM);
            case 2 -> EnumSet.of(ParticipationType.INDIVIDUAL, ParticipationType.TEAM);
            default -> EnumSet.noneOf(ParticipationType.class); // 모름
        };
        boolean team = participation.contains(ParticipationType.TEAM);

        boolean ageLimited = r.nextInt(5) == 0;
        Integer ageMin = ageLimited ? 13 + r.nextInt(7) : null;
        Integer ageMax = ageLimited ? ageMin + 5 + r.nextInt(15) : null;

        List<String> regions = r.nextInt(6) == 0 ? List.of(regionCodes.get(r.nextInt(regionCodes.size()))) : List.of();
        String host = "[견본] " + HOSTS[r.nextInt(HOSTS.length)];
        String title = "[견본] 제" + (1 + r.nextInt(20)) + "회 " + TOPICS[r.nextInt(TOPICS.length)] + " 공모전 " + (i + 1);
        String category = categoryNames.get(i % categoryNames.size());
        Long prize = r.nextInt(4) == 0 ? null : (long) (1 + r.nextInt(300)) * 100_000L;

        return new ContestRow(
                "S" + (i + 1),
                title,
                start,
                end,
                r.nextInt(3) == 0 ? LocalTime.of(18, 0) : null,
                List.of(new LinkRow("https://example.com/sample/" + (i + 1), ContestLinkKind.OFFICIAL_APPLY, true, today)),
                List.of(category),
                targets,
                ageMin,
                ageMax,
                regions.isEmpty() ? null : "[견본] 지역 제한",
                regions,
                false,
                null,
                "[견본] 참가 자격 설명",
                participation,
                team ? 2 : null,
                team ? 2 + r.nextInt(4) : null,
                null,
                MODES[r.nextInt(MODES.length)],
                "온라인",
                prize,
                null,
                null,
                host,
                null,
                EnumSet.of(HOST_TYPES[r.nextInt(HOST_TYPES.length)]),
                "견본 데이터",
                "https://example.com/sample/" + (i + 1),
                today,
                List.of());
    }
}
