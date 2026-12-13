package kr.yeollimpyo.admin.application;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import kr.yeollimpyo.admin.application.AdminInputs.ContestInput;
import kr.yeollimpyo.admin.application.AdminInputs.FestivalInput;
import kr.yeollimpyo.admin.application.AdminInputs.ScheduleInput;
import kr.yeollimpyo.admin.infra.AdminContentRepository;
import kr.yeollimpyo.admin.infra.AdminContentRepository.Page;
import kr.yeollimpyo.common.error.BadRequestException;
import kr.yeollimpyo.common.web.WebUrls;
import kr.yeollimpyo.common.error.NotFoundException;
import kr.yeollimpyo.contest.application.ContestListCache;
import kr.yeollimpyo.common.security.CurrentAdmin;
import kr.yeollimpyo.region.application.RegionDirectory;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 관리자의 공모전·축제 등록, 수정, 숨김. 바꿀 때마다 작업 기록을 남긴다. */
@Service
public class AdminContentService {

    public static final int PAGE_SIZE = 50;

    public enum Kind {
        CONTEST("contest"), FESTIVAL("festival");

        private final String table;

        Kind(String table) {
            this.table = table;
        }
    }

    private final AdminContentRepository repository;
    private final RegionDirectory regions;
    private final AdminAudit audit;
    private final JdbcClient jdbc;
    private final Clock clock;
    private final ContestListCache contestListCache;

    public AdminContentService(AdminContentRepository repository, RegionDirectory regions, AdminAudit audit,
                               JdbcClient jdbc, Clock clock, ContestListCache contestListCache) {
        this.contestListCache = contestListCache;
        this.repository = repository;
        this.regions = regions;
        this.audit = audit;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    private static final int MAX_PAGE = 100_000;

    public Page contests(@Nullable String q, int page) {
        return repository.contests(q, Math.clamp(page, 0, MAX_PAGE), PAGE_SIZE);
    }

    public Page festivals(@Nullable String q, int page) {
        return repository.festivals(q, Math.clamp(page, 0, MAX_PAGE), PAGE_SIZE);
    }

    public ContestInput contest(long id) {
        return repository.findContest(id).orElseThrow(() -> new NotFoundException("공모전을 찾을 수 없어요."));
    }

    public FestivalInput festival(long id) {
        return repository.findFestival(id).orElseThrow(() -> new NotFoundException("축제를 찾을 수 없어요."));
    }

    @Transactional
    public long createContest(long adminId, ContestInput input) {
        check(input);
        long id = repository.insertContest(input, CurrentAdmin.subject(adminId));
        audit.record(adminId, "CREATE", Kind.CONTEST.name(), id, input);
        contestListCache.invalidate();
        return id;
    }

    @Transactional
    public void updateContest(long adminId, long id, ContestInput input) {
        if (!repository.contestExists(id)) throw new NotFoundException("공모전을 찾을 수 없어요.");
        check(input);
        repository.updateContest(id, input, CurrentAdmin.subject(adminId));
        audit.record(adminId, "UPDATE", Kind.CONTEST.name(), id, input);
        contestListCache.invalidate();
    }

    @Transactional
    public long createFestival(long adminId, FestivalInput input) {
        check(input);
        long id = repository.insertFestival(input, CurrentAdmin.subject(adminId));
        audit.record(adminId, "CREATE", Kind.FESTIVAL.name(), id, input);
        return id;
    }

    @Transactional
    public void updateFestival(long adminId, long id, FestivalInput input) {
        if (!repository.festivalExists(id)) throw new NotFoundException("축제를 찾을 수 없어요.");
        check(input);
        repository.updateFestival(id, input, CurrentAdmin.subject(adminId));
        audit.record(adminId, "UPDATE", Kind.FESTIVAL.name(), id, input);
    }

    @Transactional
    public void setHidden(long adminId, Kind kind, long id, boolean hidden) {
        boolean exists = kind == Kind.CONTEST ? repository.contestExists(id) : repository.festivalExists(id);
        if (!exists) throw new NotFoundException("대상을 찾을 수 없어요.");
        if (repository.isHidden(kind.table, id) == hidden) return; // 같은 요청을 다시 보내도 기록이 늘지 않게
        repository.setHidden(kind.table, id, hidden, LocalDateTime.now(clock), CurrentAdmin.subject(adminId));
        audit.record(adminId, hidden ? "HIDE" : "UNHIDE", kind.name(), id, Map.of("hidden", hidden));
        if (kind == Kind.CONTEST) contestListCache.invalidate();
    }

    // ---- 검증(값의 앞뒤 관계와 참조. 칸마다의 길이·필수는 AdminInputs의 애너테이션)

    private void check(ContestInput c) {
        if (c.applyStart() != null && c.applyStart().isAfter(c.applyEndDate())) {
            throw new BadRequestException("접수 시작일이 마감일보다 늦어요.");
        }
        if (c.teamMin() != null && c.teamMax() != null && c.teamMin() > c.teamMax()) {
            throw new BadRequestException("팀 최소 인원이 최대 인원보다 많아요.");
        }
        if (c.ageMin() != null && c.ageMax() != null && c.ageMin() > c.ageMax()) {
            throw new BadRequestException("최소 나이가 최대 나이보다 많아요.");
        }
        for (ScheduleInput s : c.schedules()) {
            if (s.startDate() != null && s.endDate() != null && s.startDate().isAfter(s.endDate())) {
                throw new BadRequestException("일정 '" + s.label() + "'의 시작일이 종료일보다 늦어요.");
            }
        }
        List<Long> categoryIds = c.categoryIds().stream().distinct().toList();
        if (!categoryIds.isEmpty()) {
            long found = jdbc.sql("SELECT COUNT(*) FROM category WHERE id IN (:ids)").param("ids", categoryIds)
                    .query(Long.class).single();
            if (found != categoryIds.size()) throw new BadRequestException("없는 분야가 들어 있어요.");
        }
        List<String> regionCodes = c.regionCodes().stream().distinct().toList();
        if (!regionCodes.isEmpty()) {
            long found = jdbc.sql("SELECT COUNT(*) FROM region WHERE code IN (:codes)").param("codes", regionCodes)
                    .query(Long.class).single();
            if (found != regionCodes.size()) throw new BadRequestException("없는 지역 코드가 들어 있어요.");
        }
        requireWebUrl(c.sourceUrl());
        c.links().forEach(l -> requireWebUrl(l.url()));
    }

    private void check(FestivalInput f) {
        if (f.endDate() != null && f.startDate().isAfter(f.endDate())) {
            throw new BadRequestException("시작일이 종료일보다 늦어요.");
        }
        if (!regions.isSido(f.sidoCode())) throw new BadRequestException("없는 시도예요.");
        if (f.sigunguCode() != null && !regions.isSigunguOf(f.sigunguCode(), f.sidoCode())) {
            throw new BadRequestException("그 시도에 없는 시군구예요.");
        }
        if ((f.latitude() == null) != (f.longitude() == null)) {
            throw new BadRequestException("위도와 경도는 함께 넣거나 함께 비워 주세요.");
        }
        if (f.latitude() != null && (f.latitude().doubleValue() < 33 || f.latitude().doubleValue() > 39
                || f.longitude().doubleValue() < 124 || f.longitude().doubleValue() > 132)) {
            throw new BadRequestException("좌표가 우리나라 범위를 벗어나요.");
        }
        requireWebUrl(f.sourceUrl());
        f.links().forEach(l -> requireWebUrl(l.url()));
    }

    /** 화면에서 링크로 쓰이므로 http·https 주소만 받는다(javascript: 같은 주소 차단). */
    static void requireWebUrl(@Nullable String url) {
        String problem = WebUrls.problem(url);
        if (problem != null) throw new BadRequestException(problem);
    }
}
