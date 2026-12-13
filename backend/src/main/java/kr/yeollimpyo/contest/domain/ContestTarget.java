package kr.yeollimpyo.contest.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;

/** contest_target 한 행. 필터용 조회에만 쓴다. */
@Entity
@Table(name = "contest_target")
@IdClass(ContestTarget.Key.class)
public class ContestTarget {

    @Id
    private Long contestId;

    @Id
    @Enumerated(EnumType.STRING)
    private SchoolLevel schoolLevel;

    protected ContestTarget() {}

    public Long getContestId() { return contestId; }
    public SchoolLevel getSchoolLevel() { return schoolLevel; }

    public record Key(Long contestId, SchoolLevel schoolLevel) implements Serializable {}
}
