package kr.yeollimpyo.contest.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;

/** contest_host_type 한 행. 필터용 조회에만 쓴다. */
@Entity
@Table(name = "contest_host_type")
@IdClass(ContestHostType.Key.class)
public class ContestHostType {

    @Id
    private Long contestId;

    @Id
    @Enumerated(EnumType.STRING)
    private HostType hostType;

    protected ContestHostType() {}

    public Long getContestId() { return contestId; }
    public HostType getHostType() { return hostType; }

    public record Key(Long contestId, HostType hostType) implements Serializable {}
}
