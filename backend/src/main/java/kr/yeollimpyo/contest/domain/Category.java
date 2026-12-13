package kr.yeollimpyo.contest.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "category")
public class Category {

    @Id
    private Long id;

    private Long parentId;
    private String code;
    private String name;
    private String description;
    private int sortOrder;

    protected Category() {}

    public Long getId() { return id; }
    public Long getParentId() { return parentId; }
    public String getName() { return name; }
    public int getSortOrder() { return sortOrder; }
}
