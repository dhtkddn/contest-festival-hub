package kr.yeollimpyo.importer.sheet;

import java.time.LocalDate;
import kr.yeollimpyo.contest.domain.ContestLinkKind;

public record LinkRow(String url, ContestLinkKind kind, boolean primary, LocalDate verifiedOn) {}
