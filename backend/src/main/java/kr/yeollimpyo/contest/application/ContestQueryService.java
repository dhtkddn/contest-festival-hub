package kr.yeollimpyo.contest.application;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import kr.yeollimpyo.common.error.NotFoundException;
import kr.yeollimpyo.common.time.TimeConfig;
import kr.yeollimpyo.contest.application.ContestViews.CategoryNode;
import kr.yeollimpyo.contest.application.ContestViews.CategoryRef;
import kr.yeollimpyo.contest.application.ContestViews.ContestCalendar;
import kr.yeollimpyo.contest.application.ContestViews.ContestDetail;
import kr.yeollimpyo.contest.application.ContestViews.ContestPage;
import kr.yeollimpyo.contest.application.ContestViews.ContestSummary;
import kr.yeollimpyo.contest.application.ContestViews.Link;
import kr.yeollimpyo.contest.application.ContestViews.Schedule;
import kr.yeollimpyo.contest.domain.Category;
import kr.yeollimpyo.contest.domain.Contest;
import kr.yeollimpyo.contest.domain.ContestHostType;
import kr.yeollimpyo.contest.domain.ContestParticipation;
import kr.yeollimpyo.contest.domain.ContestPeriod;
import kr.yeollimpyo.contest.domain.ContestTarget;
import kr.yeollimpyo.contest.domain.HostType;
import kr.yeollimpyo.contest.domain.ParticipationType;
import kr.yeollimpyo.contest.domain.SchoolLevel;
import kr.yeollimpyo.contest.infra.ContestQueryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ContestQueryService {

    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 50;

    private final ContestQueryRepository repository;
    private final Clock clock;
    private final ContestListCache cache;

    public ContestQueryService(ContestQueryRepository repository, Clock clock, ContestListCache cache) {
        this.repository = repository;
        this.clock = clock;
        this.cache = cache;
    }

    public ContestPage list(ContestSearch search, ContestSort sort, ContestCursor after, int size) {
        // 시계는 한 번만 읽는다. WHERE 조건과 응답의 상태가 서로 다른 시각으로 계산되면 접수 중 목록에 "마감"이 섞일 수 있다
        Instant instant = clock.instant();
        if (after == null) {
            return cache.firstPage(search, sort, size, instant, () -> load(search, sort, null, size, instant));
        }
        return load(search, sort, after, size, instant);
    }

    private ContestPage load(ContestSearch search, ContestSort sort, ContestCursor after, int size, Instant instant) {
        LocalDateTime now = LocalDateTime.ofInstant(instant, TimeConfig.SEOUL);
        // 한 건 더 읽어서 다음 쪽이 있는지 안다
        List<Contest> rows = repository.findPage(search, sort, after, size + 1, now);
        boolean hasNext = rows.size() > size;
        List<Contest> page = hasNext ? rows.subList(0, size) : rows;

        String nextCursor = hasNext ? cursorOf(page.getLast(), sort).encode() : null;
        long total = cache.count(search, instant, () -> repository.count(search, now));
        return new ContestPage(summaries(page, instant), nextCursor, total);
    }

    /** 그 달에 마감하는 공모전(CT-13). 이미 마감한 것도 달력에는 남긴다. */
    public ContestCalendar calendar(ContestSearch search, YearMonth month) {
        Instant now = clock.instant();
        List<Contest> rows = repository.findEndingBetween(search, month.atDay(1), month.atEndOfMonth());
        return new ContestCalendar(month.toString(), summaries(rows, now));
    }

    /** 주어진 순서대로 요약을 만든다. 숨겼거나 없는 번호는 빠진다(찜 목록용, 마감된 것도 포함). */
    public List<ContestSummary> summariesByIds(List<Long> ids) {
        Map<Long, Contest> byId = new LinkedHashMap<>();
        repository.findVisibleByIds(ids).forEach(c -> byId.put(c.getId(), c));
        List<Contest> ordered = ids.stream().map(byId::get).filter(c -> c != null).toList();
        return summaries(ordered, clock.instant());
    }

    public boolean existsVisible(long id) {
        return repository.findVisible(id).isPresent();
    }

    public ContestDetail detail(long id) {
        Contest c = repository.findVisible(id).orElseThrow(() -> new NotFoundException("공모전을 찾을 수 없습니다."));
        List<Long> ids = List.of(id);
        Instant now = clock.instant();
        ContestPeriod period = c.period();
        return new ContestDetail(
                c.getId(), c.getTitle(), c.getRoundNo(), c.getHostName(), c.getOrganizerName(),
                period.statusAt(now), period.dDayAt(now), offset(c.getApplyStart()),
                c.getApplyEndDate(), c.getApplyEndTime(), c.isFirstCome(),
                repository.targets(ids).stream().map(ContestTarget::getSchoolLevel).sorted().toList(),
                categoriesById(ids).getOrDefault(id, List.of()),
                repository.participation(ids).stream().map(ContestParticipation::getType).sorted().toList(),
                repository.hostTypes(ids).stream().map(ContestHostType::getHostType).sorted().toList(),
                c.getProgressMode(), c.getTeamMin(), c.getTeamMax(), c.getRecruitCount(),
                c.getAgeMin(), c.getAgeMax(), c.getRegionRestrictionText(),
                c.isAffiliationRestricted(), c.getAffiliationText(), c.getEligibilityRaw(),
                c.getTotalPrizeKrw(), c.getBenefits(), c.getApplyMethod(), c.getEntryFee(),
                c.getSourceUrl(), c.getLastVerifiedOn(), c.isSample(),
                repository.schedules(id).stream().map(s -> new Schedule(s.getKind(), s.getLabel(),
                        s.getStartDate(), s.getEndDate(), s.getAtTime(), s.getMethod(), s.getMethodText(),
                        s.getPlace(), s.getMemo())).toList(),
                repository.links(id).stream().map(l -> new Link(l.getUrl(), l.getKind(), l.isPrimary(),
                        l.getVerifiedOn())).toList());
    }

    public List<CategoryNode> categoryTree() {
        List<Category> all = repository.allCategories();
        Map<Long, List<CategoryNode>> children = new LinkedHashMap<>();
        for (Category c : all) {
            if (c.getParentId() != null) {
                children.computeIfAbsent(c.getParentId(), k -> new ArrayList<>())
                        .add(new CategoryNode(c.getId(), c.getName(), List.of()));
            }
        }
        return all.stream()
                .filter(c -> c.getParentId() == null)
                .map(c -> new CategoryNode(c.getId(), c.getName(), children.getOrDefault(c.getId(), List.of())))
                .toList();
    }

    private List<ContestSummary> summaries(List<Contest> page, Instant now) {
        if (page.isEmpty()) return List.of();
        List<Long> ids = page.stream().map(Contest::getId).toList();
        Map<Long, List<SchoolLevel>> targets = group(repository.targets(ids),
                ContestTarget::getContestId, ContestTarget::getSchoolLevel);
        Map<Long, List<ParticipationType>> participation = group(repository.participation(ids),
                ContestParticipation::getContestId, ContestParticipation::getType);
        Map<Long, List<HostType>> hostTypes = group(repository.hostTypes(ids),
                ContestHostType::getContestId, ContestHostType::getHostType);
        Map<Long, List<CategoryRef>> categories = categoriesById(ids);

        return page.stream().map(c -> {
            ContestPeriod period = c.period();
            return new ContestSummary(
                    c.getId(), c.getTitle(), c.getHostName(), period.statusAt(now), period.dDayAt(now),
                    offset(c.getApplyStart()), c.getApplyEndDate(), c.getApplyEndTime(), c.isFirstCome(),
                    sorted(targets.get(c.getId())), categories.getOrDefault(c.getId(), List.of()),
                    sorted(participation.get(c.getId())), sorted(hostTypes.get(c.getId())),
                    c.getProgressMode(), c.getRegionRestrictionText(), c.getAgeMin(), c.getAgeMax(),
                    c.getAffiliationText(), c.getTotalPrizeKrw(), c.isSample());
        }).toList();
    }

    private Map<Long, List<CategoryRef>> categoriesById(List<Long> ids) {
        return repository.categories(ids).stream().collect(groupingBy(
                ContestQueryRepository.CategoryRow::contestId,
                mapping(r -> new CategoryRef(r.id(), r.name(), r.parentName()), toList())));
    }

    private static <R, V> Map<Long, List<V>> group(List<R> rows, Function<R, Long> key, Function<R, V> value) {
        return rows.stream().collect(groupingBy(key, mapping(value, toList())));
    }

    private static <E extends Comparable<E>> List<E> sorted(List<E> values) {
        if (values == null) return List.of();
        return values.stream().sorted(Comparator.naturalOrder()).toList();
    }

    private static OffsetDateTime offset(LocalDateTime local) {
        return local == null ? null : local.atZone(TimeConfig.SEOUL).toOffsetDateTime();
    }

    private static ContestCursor cursorOf(Contest c, ContestSort sort) {
        return switch (sort) {
            case DEADLINE -> ContestCursor.deadline(c.period().closesAt(), c.getId());
            case LATEST -> ContestCursor.latest(c.getCreatedAt(), c.getId());
            case PRIZE -> ContestCursor.prize(c.getTotalPrizeKrw(), c.getId());
            case CLOSED -> ContestCursor.closed(c.period().closesAt(), c.getId());
        };
    }
}
