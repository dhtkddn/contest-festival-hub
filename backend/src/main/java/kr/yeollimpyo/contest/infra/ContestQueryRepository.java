package kr.yeollimpyo.contest.infra;

import static kr.yeollimpyo.contest.domain.QCategory.category;
import static kr.yeollimpyo.contest.domain.QContest.contest;
import static kr.yeollimpyo.contest.domain.QContestCategory.contestCategory;
import static kr.yeollimpyo.contest.domain.QContestHostType.contestHostType;
import static kr.yeollimpyo.contest.domain.QContestLink.contestLink;
import static kr.yeollimpyo.contest.domain.QContestParticipation.contestParticipation;
import static kr.yeollimpyo.contest.domain.QContestRegionRestriction.contestRegionRestriction;
import static kr.yeollimpyo.contest.domain.QContestSchedule.contestSchedule;
import static kr.yeollimpyo.contest.domain.QContestTarget.contestTarget;

import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.Projections;
import com.querydsl.core.types.EntityPath;
import com.querydsl.core.types.OrderSpecifier;
import com.querydsl.core.types.Predicate;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.NumberPath;
import com.querydsl.core.types.dsl.TimeExpression;
import com.querydsl.jpa.JPAExpressions;
import com.querydsl.jpa.impl.JPAQueryFactory;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import kr.yeollimpyo.contest.application.ContestCursor;
import kr.yeollimpyo.contest.application.ContestSearch;
import kr.yeollimpyo.contest.application.ContestSort;
import kr.yeollimpyo.contest.domain.Category;
import kr.yeollimpyo.contest.domain.Contest;
import kr.yeollimpyo.contest.domain.ContestHostType;
import kr.yeollimpyo.contest.domain.ContestLink;
import kr.yeollimpyo.contest.domain.ContestParticipation;
import kr.yeollimpyo.contest.domain.ContestSchedule;
import kr.yeollimpyo.contest.domain.ContestStatus;
import kr.yeollimpyo.contest.domain.ContestTarget;
import kr.yeollimpyo.contest.domain.QCategory;
import org.springframework.stereotype.Repository;

/**
 * 공모전 조회 쿼리. 상태는 저장하지 않으므로(ADR-0002) 기준 시각으로 WHERE 조건을 만든다.
 * 규칙은 {@link kr.yeollimpyo.contest.domain.ContestPeriod}와 같아야 하며 ContestQueryIT가 경계를 확인한다.
 */
@Repository
public class ContestQueryRepository {

    private final JPAQueryFactory query;

    public ContestQueryRepository(JPAQueryFactory query) {
        this.query = query;
    }

    /** 커서 다음부터 limit건. 숨긴 공모전은 뺀다. */
    public List<Contest> findPage(ContestSearch search, ContestSort sort, ContestCursor after, int limit, LocalDateTime now) {
        return query.selectFrom(contest)
                .where(filters(search, now), after == null ? null : after(after))
                .orderBy(orderBy(sort))
                .limit(limit)
                .fetch();
    }

    public long count(ContestSearch search, LocalDateTime now) {
        Long n = query.select(contest.id.count()).from(contest).where(filters(search, now)).fetchOne();
        return n == null ? 0 : n;
    }

    /** 마감일이 [from, to]인 공모전 전부(상태와 관계없이). 공고 달력용(CT-13). */
    public List<Contest> findEndingBetween(ContestSearch search, LocalDate from, LocalDate to) {
        return query.selectFrom(contest)
                .where(conditions(search), contest.applyEndDate.between(from, to))
                .orderBy(orderBy(ContestSort.DEADLINE))
                .fetch();
    }

    public Optional<Contest> findVisible(long id) {
        return Optional.ofNullable(query.selectFrom(contest)
                .where(contest.id.eq(id), contest.hiddenAt.isNull())
                .fetchOne());
    }

    /** 번호로 여러 건. 숨긴 것은 빠진다(찜 목록용). */
    public List<Contest> findVisibleByIds(Collection<Long> ids) {
        if (ids.isEmpty()) return List.of();
        return query.selectFrom(contest).where(contest.id.in(ids), contest.hiddenAt.isNull()).fetch();
    }

    // ---- 딸린 표 묶음 읽기(N+1 방지) ----

    public List<ContestTarget> targets(Collection<Long> ids) {
        return query.selectFrom(contestTarget).where(contestTarget.contestId.in(ids)).fetch();
    }

    public List<ContestParticipation> participation(Collection<Long> ids) {
        return query.selectFrom(contestParticipation).where(contestParticipation.contestId.in(ids)).fetch();
    }

    public List<ContestHostType> hostTypes(Collection<Long> ids) {
        return query.selectFrom(contestHostType).where(contestHostType.contestId.in(ids)).fetch();
    }

    /** (공모전, 분야, 대분류 이름) 행. 분야 순서대로. */
    public record CategoryRow(Long contestId, Long id, String name, String parentName) {}

    public List<CategoryRow> categories(Collection<Long> ids) {
        QCategory parent = new QCategory("parent");
        return query.select(Projections.constructor(CategoryRow.class,
                        contestCategory.contestId, category.id, category.name, parent.name))
                .from(contestCategory)
                .join(category).on(category.id.eq(contestCategory.categoryId))
                .leftJoin(parent).on(parent.id.eq(category.parentId))
                .where(contestCategory.contestId.in(ids))
                .orderBy(category.sortOrder.asc(), category.id.asc())
                .fetch();
    }

    public List<ContestSchedule> schedules(long contestId) {
        return query.selectFrom(contestSchedule)
                .where(contestSchedule.contestId.eq(contestId))
                .orderBy(contestSchedule.sortOrder.asc(), contestSchedule.id.asc())
                .fetch();
    }

    public List<ContestLink> links(long contestId) {
        return query.selectFrom(contestLink)
                .where(contestLink.contestId.eq(contestId))
                .orderBy(contestLink.isPrimary.desc(), contestLink.id.asc())
                .fetch();
    }

    public List<Category> allCategories() {
        return query.selectFrom(category).orderBy(category.sortOrder.asc(), category.id.asc()).fetch();
    }

    // ---- 조건 ----

    private Predicate filters(ContestSearch s, LocalDateTime now) {
        return conditions(s).and(statusIn(s, now));
    }

    /** 상태를 뺀 나머지 조건. 숨긴 공모전은 항상 뺀다. */
    private BooleanBuilder conditions(ContestSearch s) {
        BooleanBuilder where = new BooleanBuilder(contest.hiddenAt.isNull());
        if (!s.levels().isEmpty()) {
            where.and(hasRow(contestTarget, contestTarget.contestId, contestTarget.schoolLevel.in(s.levels())));
        }
        if (!s.categoryIds().isEmpty()) {
            QCategory c = new QCategory("filterCategory");
            where.and(hasRow(contestCategory, contestCategory.contestId,
                    contestCategory.categoryId.in(JPAExpressions.select(c.id).from(c)
                            .where(c.id.in(s.categoryIds()).or(c.parentId.in(s.categoryIds()))))));
        }
        if (!s.participation().isEmpty()) {
            where.and(hasRow(contestParticipation, contestParticipation.contestId,
                    contestParticipation.type.in(s.participation())));
        }
        if (!s.hostTypes().isEmpty()) {
            where.and(hasRow(contestHostType, contestHostType.contestId, contestHostType.hostType.in(s.hostTypes())));
        }
        if (!s.modes().isEmpty()) {
            where.and(contest.progressMode.in(s.modes()));
        }
        if (s.noRegionLimit()) {
            // 시군구처럼 코드로 옮기지 못한 제한도 글로 남아 있으므로 둘 다 비어야 "지역 제한 없음"
            where.and(JPAExpressions.selectOne().from(contestRegionRestriction)
                    .where(contestRegionRestriction.contestId.eq(contest.id)).notExists());
            where.and(contest.regionRestrictionText.isNull().or(contest.regionRestrictionText.trim().isEmpty()));
        }
        if (s.age() != null) {
            where.and(contest.ageMin.isNull().or(contest.ageMin.loe(s.age())));
            where.and(contest.ageMax.isNull().or(contest.ageMax.goe(s.age())));
        }
        if (s.q() != null) {
            // contains는 QueryDSL이 %, _를 이스케이프한다(검색어의 %를 글자 그대로 찾음, ContestQueryIT)
            where.and(contest.title.contains(s.q()).or(contest.hostName.contains(s.q())));
        }
        return where;
    }

    /** 딸린 표에 이 공모전의 행 중 조건에 맞는 것이 하나라도 있다(필터 값 OR). */
    private static BooleanExpression hasRow(EntityPath<?> table, NumberPath<Long> contestId, Predicate condition) {
        return JPAExpressions.selectOne().from(table).where(contestId.eq(contest.id), condition).exists();
    }

    /** ContestPeriod와 같은 규칙: 마감 시각 없으면 그날 끝까지, 있으면 그 시각부터 마감. 시작 없으면 접수 중. */
    private static BooleanExpression statusIn(ContestSearch s, LocalDateTime now) {
        BooleanExpression notClosed = contest.applyEndDate.gt(now.toLocalDate())
                .or(contest.applyEndDate.eq(now.toLocalDate())
                        .and(contest.applyEndTime.isNull().or(contest.applyEndTime.gt(now.toLocalTime()))));
        boolean open = s.statuses().contains(ContestStatus.OPEN);
        boolean upcoming = s.statuses().contains(ContestStatus.UPCOMING);
        if (open && upcoming) return notClosed;
        if (upcoming) return notClosed.and(contest.applyStart.gt(now));
        if (open) return notClosed.and(contest.applyStart.isNull().or(contest.applyStart.loe(now)));
        return notClosed.not();
    }

    private static TimeExpression<java.time.LocalTime> effectiveEndTime() {
        return Expressions.timeTemplate(java.time.LocalTime.class, "coalesce({0}, {1})",
                contest.applyEndTime, ContestCursor.END_OF_DAY);
    }

    private static OrderSpecifier<?>[] orderBy(ContestSort sort) {
        return switch (sort) {
            case DEADLINE -> new OrderSpecifier<?>[] {
                    contest.applyEndDate.asc(), effectiveEndTime().asc(), contest.id.asc()};
            case LATEST -> new OrderSpecifier<?>[] {contest.createdAt.desc(), contest.id.desc()};
            case PRIZE -> new OrderSpecifier<?>[] {contest.totalPrizeKrw.desc().nullsLast(), contest.id.desc()};
            case CLOSED -> new OrderSpecifier<?>[] {
                    contest.applyEndDate.desc(), effectiveEndTime().desc(), contest.id.desc()};
        };
    }

    /** 정렬 순서에서 커서 항목보다 뒤에 오는 것. */
    private static BooleanExpression after(ContestCursor c) {
        return switch (c.sort()) {
            case DEADLINE -> contest.applyEndDate.gt(c.endDate())
                    .or(contest.applyEndDate.eq(c.endDate()).and(effectiveEndTime().gt(c.endTime())))
                    .or(contest.applyEndDate.eq(c.endDate()).and(effectiveEndTime().eq(c.endTime()))
                            .and(contest.id.gt(c.id())));
            case CLOSED -> contest.applyEndDate.lt(c.endDate())
                    .or(contest.applyEndDate.eq(c.endDate()).and(effectiveEndTime().lt(c.endTime())))
                    .or(contest.applyEndDate.eq(c.endDate()).and(effectiveEndTime().eq(c.endTime()))
                            .and(contest.id.lt(c.id())));
            case LATEST -> contest.createdAt.lt(c.createdAt())
                    .or(contest.createdAt.eq(c.createdAt()).and(contest.id.lt(c.id())));
            case PRIZE -> c.prize() == null
                    ? contest.totalPrizeKrw.isNull().and(contest.id.lt(c.id()))
                    : contest.totalPrizeKrw.lt(c.prize())
                            .or(contest.totalPrizeKrw.eq(c.prize()).and(contest.id.lt(c.id())))
                            .or(contest.totalPrizeKrw.isNull());
        };
    }
}
