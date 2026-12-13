package kr.yeollimpyo.contest.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "contest_link")
public class ContestLink {

    @Id
    private Long id;

    private Long contestId;
    private String url;

    @Enumerated(EnumType.STRING)
    private ContestLinkKind kind;

    private boolean isPrimary;
    private LocalDate verifiedOn;
    private LocalDateTime lastCheckedAt;
    private Integer lastStatus;
    private int failCount;

    protected ContestLink() {}

    public Long getId() { return id; }
    public Long getContestId() { return contestId; }
    public String getUrl() { return url; }
    public ContestLinkKind getKind() { return kind; }
    public boolean isPrimary() { return isPrimary; }
    public LocalDate getVerifiedOn() { return verifiedOn; }
}
