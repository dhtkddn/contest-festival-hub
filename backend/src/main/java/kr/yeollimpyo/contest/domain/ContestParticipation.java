package kr.yeollimpyo.contest.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;

/** contest_participation 한 행. 필터용 조회에만 쓴다. */
@Entity
@Table(name = "contest_participation")
@IdClass(ContestParticipation.Key.class)
public class ContestParticipation {

    @Id
    private Long contestId;

    @Id
    @Enumerated(EnumType.STRING)
    private ParticipationType type;

    protected ContestParticipation() {}

    public Long getContestId() { return contestId; }
    public ParticipationType getType() { return type; }

    public record Key(Long contestId, ParticipationType type) implements Serializable {}
}
