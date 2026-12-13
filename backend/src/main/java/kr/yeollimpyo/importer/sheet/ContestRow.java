package kr.yeollimpyo.importer.sheet;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import kr.yeollimpyo.contest.domain.HostType;
import kr.yeollimpyo.contest.domain.ParticipationType;
import kr.yeollimpyo.contest.domain.ProgressMode;
import kr.yeollimpyo.contest.domain.SchoolLevel;

/** 시트 한 행을 테이블에 넣기 좋게 바꾼 값. 대응 규칙은 docs/data-mapping.md. */
public record ContestRow(
        String sheetId,
        String title,
        LocalDate applyStart,
        LocalDate applyEndDate,
        LocalTime applyEndTime,
        List<LinkRow> links,
        List<String> categoryNames,
        Set<SchoolLevel> targets,
        Integer ageMin,
        Integer ageMax,
        String regionRestrictionText,
        List<String> regionCodes,
        boolean affiliationRestricted,
        String affiliationText,
        String eligibilityRaw,
        Set<ParticipationType> participation,
        Integer teamMin,
        Integer teamMax,
        Integer recruitCount,
        ProgressMode progressMode,
        String applyMethod,
        Long totalPrizeKrw,
        String benefits,
        String entryFee,
        String hostName,
        String organizerName,
        Set<HostType> hostTypes,
        String internalNote,
        String sourceUrl,
        LocalDate lastVerifiedOn,
        List<String> warnings) {}
