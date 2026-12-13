package kr.yeollimpyo.importer.sheet;

import static kr.yeollimpyo.importer.sheet.SheetValues.date;
import static kr.yeollimpyo.importer.sheet.SheetValues.flag;
import static kr.yeollimpyo.importer.sheet.SheetValues.integer;
import static kr.yeollimpyo.importer.sheet.SheetValues.text;
import static kr.yeollimpyo.importer.sheet.SheetValues.time;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import kr.yeollimpyo.contest.domain.ContestLinkKind;
import kr.yeollimpyo.contest.domain.HostType;
import kr.yeollimpyo.contest.domain.ParticipationType;
import kr.yeollimpyo.contest.domain.ProgressMode;
import kr.yeollimpyo.contest.domain.SchoolLevel;

/**
 * "공모전 (개발용)" 탭 한 행 → ContestRow.
 * 여러 값이 섞인 칸은 키워드로 짐작하지 않고 시트에 실제로 나온 값의 표로만 바꾼다
 * ("단체 (개인 불가)"에 "개인"이 들어 있어 키워드 방식은 틀린다). 표에 없는 값은 경고.
 */
public class ContestRowMapper {

    private static final Map<String, Set<ParticipationType>> PARTICIPATION = Map.of(
            "개인", EnumSet.of(ParticipationType.INDIVIDUAL),
            "팀", EnumSet.of(ParticipationType.TEAM),
            "개인 또는 팀", EnumSet.of(ParticipationType.INDIVIDUAL, ParticipationType.TEAM),
            "단체 (개인 불가)", EnumSet.of(ParticipationType.ORGANIZATION),
            "개인 (Track 01), 기관 (Track 02)", EnumSet.of(ParticipationType.INDIVIDUAL, ParticipationType.ORGANIZATION));

    private static final Map<String, HostType> HOST_TYPE = Map.of(
            "정부", HostType.GOV,
            "공공기관", HostType.PUBLIC,
            "기업", HostType.COMPANY,
            "대학", HostType.UNIVERSITY,
            "민간 단체", HostType.NONPROFIT);

    private static final Map<String, ProgressMode> PROGRESS = Map.of(
            "온라인", ProgressMode.ONLINE,
            "오프라인", ProgressMode.OFFLINE,
            "혼합", ProgressMode.HYBRID,
            "작품 제출", ProgressMode.SUBMISSION);

    private static final Map<String, ContestLinkKind> LINK_KIND = Map.of(
            "공식 신청", ContestLinkKind.OFFICIAL_APPLY,
            "공식 안내", ContestLinkKind.OFFICIAL_NOTICE,
            "공식 홈페이지", ContestLinkKind.OFFICIAL_HOME,
            "모음 사이트", ContestLinkKind.AGGREGATOR,
            "정부 보도자료", ContestLinkKind.PRESS,
            "보도자료", ContestLinkKind.PRESS);

    private static final Map<String, SchoolLevel> TARGET_COLUMNS = new LinkedHashMap<>();

    static {
        TARGET_COLUMNS.put("초등", SchoolLevel.ELEMENTARY);
        TARGET_COLUMNS.put("중등", SchoolLevel.MIDDLE);
        TARGET_COLUMNS.put("고등", SchoolLevel.HIGH);
        TARGET_COLUMNS.put("대학", SchoolLevel.UNIVERSITY);
        TARGET_COLUMNS.put("일반", SchoolLevel.GENERAL);
    }

    private static final long KRW_PER_MANWON = 10_000L;

    private final RegionMatcher regions;

    public ContestRowMapper(RegionMatcher regions) {
        this.regions = regions;
    }

    public ContestRow map(Map<String, String> row) {
        String id = text(row.get("공모전 ID"));
        List<String> warnings = new ArrayList<>();

        Set<SchoolLevel> targets = EnumSet.noneOf(SchoolLevel.class);
        TARGET_COLUMNS.forEach((column, level) -> {
            if (flag(row.get(column))) targets.add(level);
        });

        List<String> categories = new ArrayList<>();
        for (String column : List.of("분야 1", "분야 2", "분야 3")) {
            String v = text(row.get(column));
            if (v != null) categories.add(v);
        }

        Set<ParticipationType> participation = EnumSet.noneOf(ParticipationType.class);
        String participationText = text(row.get("참가 형태"));
        if (participationText != null) {
            Set<ParticipationType> mapped = PARTICIPATION.get(participationText);
            if (mapped == null) warnings.add(id + " 참가 형태 '" + participationText + "'는 대응표에 없어 비워 둡니다");
            else participation.addAll(mapped);
        }

        Set<HostType> hostTypes = EnumSet.noneOf(HostType.class);
        String hostTypeText = text(row.get("주최 유형"));
        if (hostTypeText != null) {
            for (String part : hostTypeText.split("·")) {
                HostType t = HOST_TYPE.get(part.strip());
                if (t == null) warnings.add(id + " 주최 유형 '" + part.strip() + "'는 대응표에 없어 비워 둡니다");
                else hostTypes.add(t);
            }
        }

        ProgressMode progress = null;
        String progressText = text(row.get("진행 방식"));
        if (progressText != null) {
            progress = PROGRESS.get(progressText);
            if (progress == null) warnings.add(id + " 진행 방식 '" + progressText + "'는 대응표에 없어 비워 둡니다");
        }

        List<LinkRow> links = new ArrayList<>();
        String applyUrl = text(row.get("신청 링크"));
        if (applyUrl != null) {
            String kindText = text(row.get("링크 종류"));
            ContestLinkKind kind = kindText == null ? ContestLinkKind.OTHER : LINK_KIND.get(kindText);
            if (kind == null) {
                warnings.add(id + " 링크 종류 '" + kindText + "'는 대응표에 없어 OTHER로 둡니다");
                kind = ContestLinkKind.OTHER;
            }
            links.add(new LinkRow(applyUrl, kind, true, date(row.get("링크 확인일"))));
        }
        String extraUrl = text(row.get("보조 링크"));
        if (extraUrl != null) links.add(new LinkRow(extraUrl, ContestLinkKind.OTHER, false, null));

        String regionText = text(row.get("지역 제한"));
        RegionMatch region = regions.restriction(regionText);
        region.warnings().forEach(w -> warnings.add(id + " " + w));

        String eligibility = text(row.get("참가 자격 (원문)"));
        String note = text(row.get("비고"));
        if (mentionsFirstCome(eligibility) || mentionsFirstCome(note)) {
            warnings.add(id + " '선착순' 언급이 있습니다. first_come은 관리자가 확인해 켭니다");
        }

        Integer prizeManwon = integer(row.get("총상금 (만 원)"));
        String affiliation = text(row.get("소속 제한"));

        return new ContestRow(
                id,
                text(row.get("공모전명")),
                date(row.get("접수 시작")),
                date(row.get("접수 마감")),
                time(row.get("마감 시각")),
                links,
                categories,
                targets,
                integer(row.get("최소 나이")),
                integer(row.get("최대 나이")),
                regionText,
                region.codes(),
                affiliation != null,
                affiliation,
                eligibility,
                participation,
                integer(row.get("팀 최소 인원")),
                integer(row.get("팀 최대 인원")),
                integer(row.get("선발 인원")),
                progress,
                text(row.get("접수 방법")),
                prizeManwon == null ? null : prizeManwon * KRW_PER_MANWON,
                text(row.get("부가 혜택")),
                text(row.get("참가비")),
                text(row.get("주최")),
                text(row.get("주관")),
                hostTypes,
                note,
                applyUrl,
                date(row.get("링크 확인일")),
                warnings);
    }

    private static boolean mentionsFirstCome(String s) {
        return s != null && s.contains("선착순");
    }
}
