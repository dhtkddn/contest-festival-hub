package kr.yeollimpyo.contest.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;

/** contest_region_restriction 한 행. 필터용 조회에만 쓴다. */
@Entity
@Table(name = "contest_region_restriction")
@IdClass(ContestRegionRestriction.Key.class)
public class ContestRegionRestriction {

    @Id
    private Long contestId;

    @Id
    
    private String regionCode;

    protected ContestRegionRestriction() {}

    public Long getContestId() { return contestId; }
    public String getRegionCode() { return regionCode; }

    public record Key(Long contestId, String regionCode) implements Serializable {}
}
