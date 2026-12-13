package kr.yeollimpyo.contest.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;

/** contest_category 한 행. 필터용 조회에만 쓴다. */
@Entity
@Table(name = "contest_category")
@IdClass(ContestCategory.Key.class)
public class ContestCategory {

    @Id
    private Long contestId;

    @Id
    
    private Long categoryId;

    protected ContestCategory() {}

    public Long getContestId() { return contestId; }
    public Long getCategoryId() { return categoryId; }

    public record Key(Long contestId, Long categoryId) implements Serializable {}
}
