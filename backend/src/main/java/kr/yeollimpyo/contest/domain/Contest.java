package kr.yeollimpyo.contest.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 공모전 회차. 조회 위주라 연관 관계를 엔티티로 잇지 않고(지연 로딩·N+1 방지),
 * 딸린 표(대상, 분야 등)는 id로 따로 묶어 읽는다.
 */
@Entity
@Table(name = "contest")
public class Contest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long seriesId;
    private String importKey;
    private String title;
    private Integer roundNo;
    private String hostName;
    private String organizerName;
    private Integer teamMin;
    private Integer teamMax;
    private Integer recruitCount;

    @Enumerated(EnumType.STRING)
    private ProgressMode progressMode;

    private LocalDateTime applyStart;
    private LocalDate applyEndDate;
    private LocalTime applyEndTime;

    /** DB가 계산하는 열(V9). 조회 조건과 정렬에만 쓴다. 규칙은 {@link ContestPeriod#closesAt()}와 같다 */
    @Column(insertable = false, updatable = false)
    private LocalDateTime applyClosesAt;

    private boolean firstCome;
    private Integer ageMin;
    private Integer ageMax;
    private String ageBasis;
    private LocalDate birthFrom;
    private LocalDate birthTo;
    private String regionRestrictionText;
    private boolean affiliationRestricted;
    private String affiliationText;

    @Column(columnDefinition = "text")
    private String eligibilityRaw;

    private Long totalPrizeKrw;
    private String benefits;
    private String applyMethod;
    private String entryFee;
    private String internalNote;
    private String sourceUrl;
    private LocalDate lastVerifiedOn;
    private boolean isSample;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String createdBy;
    private String updatedBy;
    private LocalDateTime hiddenAt;

    protected Contest() {}

    public ContestPeriod period() {
        return new ContestPeriod(applyStart, applyEndDate, applyEndTime);
    }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public Integer getRoundNo() { return roundNo; }
    public String getHostName() { return hostName; }
    public String getOrganizerName() { return organizerName; }
    public Integer getTeamMin() { return teamMin; }
    public Integer getTeamMax() { return teamMax; }
    public Integer getRecruitCount() { return recruitCount; }
    public ProgressMode getProgressMode() { return progressMode; }
    public LocalDateTime getApplyStart() { return applyStart; }
    public LocalDate getApplyEndDate() { return applyEndDate; }
    public LocalTime getApplyEndTime() { return applyEndTime; }
    public LocalDateTime getApplyClosesAt() { return applyClosesAt; }
    public boolean isFirstCome() { return firstCome; }
    public Integer getAgeMin() { return ageMin; }
    public Integer getAgeMax() { return ageMax; }
    public String getRegionRestrictionText() { return regionRestrictionText; }
    public boolean isAffiliationRestricted() { return affiliationRestricted; }
    public String getAffiliationText() { return affiliationText; }
    public String getEligibilityRaw() { return eligibilityRaw; }
    public Long getTotalPrizeKrw() { return totalPrizeKrw; }
    public String getBenefits() { return benefits; }
    public String getApplyMethod() { return applyMethod; }
    public String getEntryFee() { return entryFee; }
    public String getSourceUrl() { return sourceUrl; }
    public LocalDate getLastVerifiedOn() { return lastVerifiedOn; }
    public boolean isSample() { return isSample; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getHiddenAt() { return hiddenAt; }
}
