package kr.yeollimpyo.contest.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(name = "contest_schedule")
public class ContestSchedule {

    @Id
    private Long id;

    private Long contestId;

    @Enumerated(EnumType.STRING)
    private ScheduleKind kind;

    private String label;
    private LocalDate startDate;
    private LocalDate endDate;
    private LocalTime atTime;

    @Enumerated(EnumType.STRING)
    private ScheduleMethod method;

    private String methodText;
    private String place;
    private String memo;
    private int sortOrder;

    protected ContestSchedule() {}

    public Long getId() { return id; }
    public Long getContestId() { return contestId; }
    public ScheduleKind getKind() { return kind; }
    public String getLabel() { return label; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public LocalTime getAtTime() { return atTime; }
    public ScheduleMethod getMethod() { return method; }
    public String getMethodText() { return methodText; }
    public String getPlace() { return place; }
    public String getMemo() { return memo; }
    public int getSortOrder() { return sortOrder; }
}
