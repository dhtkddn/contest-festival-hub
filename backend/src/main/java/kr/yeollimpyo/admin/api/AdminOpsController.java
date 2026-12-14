package kr.yeollimpyo.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import kr.yeollimpyo.admin.application.AdminAudit;
import kr.yeollimpyo.common.error.BadRequestException;
import kr.yeollimpyo.common.error.NotFoundException;
import kr.yeollimpyo.common.security.CurrentAdmin;
import kr.yeollimpyo.importer.InitialDataImporter;
import kr.yeollimpyo.contest.application.ContestListCache;
import kr.yeollimpyo.importer.InitialDataImporter.ContestCsvReport;
import kr.yeollimpyo.importer.publicdata.PublicFestivalImporter;
import kr.yeollimpyo.importer.publicdata.PublicFestivalReport;
import kr.yeollimpyo.importer.sheet.SheetFormatException;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 관리자의 CSV 일괄 등록, 의견함, 운영 수치. */
@Tag(name = "관리자")
@RestController
@RequestMapping("/api/v1/admin")
public class AdminOpsController {

    static final int CONTEST_CSV_MAX_BYTES = 1024 * 1024;
    static final int FESTIVAL_CSV_MAX_BYTES = 5 * 1024 * 1024;

    public enum FeedbackStatus { NEW, CHECKED, PLANNED, DONE, REJECTED }

    public record FeedbackRow(long id, String message, @Nullable String choiceAnswer, FeedbackStatus status,
                              @Nullable String rejectReason, LocalDateTime createdAt, @Nullable LocalDateTime resolvedAt) {}

    public record FeedbackUpdate(@NotNull FeedbackStatus status, @Nullable @Size(max = 200) String rejectReason) {}

    public record Stats(long members, long verifiedMembers, long bookmarks, long openContests, long upcomingFestivals,
                        long hiddenContests, long hiddenFestivals, long newFeedback, long notificationsSent7d,
                        long notificationsFailed7d, long deadLinks, Map<String, Long> usageEvents7d,
                        long visitors7d, long visitorsTotal, long notificationClicks7d,
                        Map<String, Long> landingsBySource7d, Map<String, Long> feedbackByStatus) {}

    private final InitialDataImporter contestImporter;
    private final PublicFestivalImporter festivalImporter;
    private final AdminAudit audit;
    private final JdbcClient jdbc;
    private final Clock clock;
    private final ContestListCache contestListCache;

    public AdminOpsController(InitialDataImporter contestImporter, PublicFestivalImporter festivalImporter,
                              AdminAudit audit, JdbcClient jdbc, Clock clock, ContestListCache contestListCache) {
        this.contestListCache = contestListCache;
        this.contestImporter = contestImporter;
        this.festivalImporter = festivalImporter;
        this.audit = audit;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    // ---- CSV 일괄 등록 (파일 저장 없이 본문으로 받는다. 크기와 형식을 검사한다)

    @Operation(summary = "공모전 CSV 일괄 등록", description = "형식은 data/initial/contests.csv와 같다(UTF-8, 1MB까지). "
            + "dryRun=true면 검사만 한다. 한 행이라도 읽지 못하면 아무것도 넣지 않는다.")
    @PostMapping(value = "/imports/contests", consumes = "text/csv")
    public ContestCsvReport importContests(@AuthenticationPrincipal Jwt jwt, @RequestBody byte[] body,
                                           @RequestParam(defaultValue = "true") boolean dryRun) {
        if (body.length > CONTEST_CSV_MAX_BYTES) throw new BadRequestException("파일이 너무 커요(1MB까지).");
        String csv;
        try {
            csv = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(body)).toString();
        } catch (CharacterCodingException e) {
            throw new BadRequestException("UTF-8로 저장한 CSV만 받을 수 있어요.");
        }
        long adminId = CurrentAdmin.id(jwt);
        ContestCsvReport report = contestImporter.importContestCsv(csv, dryRun, CurrentAdmin.subject(adminId));
        if (report.applied()) {
            audit.record(adminId, "IMPORT", "CONTEST", null, Map.of("added", report.added(), "existing", report.existing()));
            contestListCache.invalidate();
        }
        return report;
    }

    @Operation(summary = "공공데이터 축제 CSV 가져오기", description = "전국문화축제표준데이터 CSV(5MB까지). 같은 축제는 갱신한다.")
    @PostMapping(value = "/imports/festivals", consumes = "text/csv")
    public PublicFestivalReport importFestivals(@AuthenticationPrincipal Jwt jwt, @RequestBody byte[] body) {
        if (body.length > FESTIVAL_CSV_MAX_BYTES) throw new BadRequestException("파일이 너무 커요(5MB까지).");
        Path temp = null;
        try {
            temp = Files.createTempFile("festival-import", ".csv");
            Files.write(temp, body);
            PublicFestivalReport report = festivalImporter.importFile(temp);
            audit.record(CurrentAdmin.id(jwt), "IMPORT", "FESTIVAL", null,
                    Map.of("inserted", report.inserted(), "updated", report.updated(), "skipped", report.skipped()));
            return report;
        } catch (SheetFormatException e) {
            throw new BadRequestException(e.getMessage());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                    // 임시 파일은 못 지워도 요청 결과에는 영향이 없다
                }
            }
        }
    }

    // ---- 의견함

    @Operation(summary = "받은 의견", description = "최근 200건. status로 거른다.")
    @GetMapping("/inbox/feedback")
    public List<FeedbackRow> feedback(@RequestParam @Nullable FeedbackStatus status) {
        return jdbc.sql("""
                SELECT id, message, choice_answer, status, reject_reason, created_at, resolved_at
                FROM feedback WHERE (:status IS NULL OR status = :status) ORDER BY id DESC LIMIT 200""")
                .param("status", status == null ? null : status.name())
                .query((rs, i) -> new FeedbackRow(rs.getLong("id"), rs.getString("message"), rs.getString("choice_answer"),
                        FeedbackStatus.valueOf(rs.getString("status")), rs.getString("reject_reason"),
                        rs.getObject("created_at", LocalDateTime.class), rs.getObject("resolved_at", LocalDateTime.class)))
                .list();
    }

    @Operation(summary = "의견 처리 상태 바꾸기", description = "확인, 반영 예정, 반영 완료, 반영 안 함(이유).")
    @PatchMapping("/inbox/feedback/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateFeedback(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody FeedbackUpdate body) {
        boolean resolved = body.status() == FeedbackStatus.DONE || body.status() == FeedbackStatus.REJECTED;
        String reason = body.status() == FeedbackStatus.REJECTED ? body.rejectReason() : null;
        int updated = jdbc.sql("UPDATE feedback SET status = ?, reject_reason = ?, resolved_at = ? WHERE id = ?")
                .params(body.status().name(), reason, resolved ? LocalDateTime.now(clock) : null, id).update();
        if (updated == 0) throw new NotFoundException("의견을 찾을 수 없어요.");
        audit.record(CurrentAdmin.id(jwt), "STATUS", "FEEDBACK", id, body);
    }

    // ---- 운영 수치(실제 값만. 부풀리거나 채우지 않는다)

    @Operation(summary = "운영 수치")
    @GetMapping("/stats")
    public Stats stats() {
        LocalDate today = LocalDate.now(clock);
        LocalDateTime weekAgo = LocalDateTime.now(clock).minusDays(7);
        Map<String, Long> usage = new java.util.TreeMap<>();
        jdbc.sql("SELECT type, COUNT(*) AS n FROM usage_event WHERE at >= ? GROUP BY type").param(weekAgo)
                .query((rs, i) -> usage.put(rs.getString("type"), rs.getLong("n"))).list();
        // 들어온 곳(링크의 utm_source). 알림 메일·푸시의 링크에는 notify가 붙어 있어 "알림을 눌러 들어온 수"가 된다
        Map<String, Long> landings = new java.util.TreeMap<>();
        jdbc.sql("""
                SELECT COALESCE(JSON_UNQUOTE(JSON_EXTRACT(props, '$.source')), 'none') AS source, COUNT(*) AS n
                FROM usage_event WHERE type = 'LANDING' AND at >= ? GROUP BY source""").param(weekAgo)
                .query((rs, i) -> landings.put(rs.getString("source"), rs.getLong("n"))).list();
        Map<String, Long> feedback = new java.util.TreeMap<>();
        jdbc.sql("SELECT status, COUNT(*) AS n FROM feedback GROUP BY status")
                .query((rs, i) -> feedback.put(rs.getString("status"), rs.getLong("n"))).list();
        return new Stats(
                count("SELECT COUNT(*) FROM member"),
                count("SELECT COUNT(*) FROM member WHERE email_verified_at IS NOT NULL"),
                count("SELECT COUNT(*) FROM bookmark"),
                count("SELECT COUNT(*) FROM contest WHERE hidden_at IS NULL AND is_sample = FALSE AND apply_end_date >= ?", today),
                count("SELECT COUNT(*) FROM festival WHERE hidden_at IS NULL AND is_sample = FALSE "
                        + "AND COALESCE(end_date, start_date) >= ?", today),
                count("SELECT COUNT(*) FROM contest WHERE hidden_at IS NOT NULL"),
                count("SELECT COUNT(*) FROM festival WHERE hidden_at IS NOT NULL"),
                count("SELECT COUNT(*) FROM feedback WHERE status = 'NEW'"),
                count("SELECT COUNT(*) FROM notification_log WHERE status = 'SENT' AND created_at >= ?", weekAgo),
                count("SELECT COUNT(*) FROM notification_log WHERE status = 'FAILED' AND created_at >= ?", weekAgo),
                // 죽은 링크 목록(LinkCheckRepository.dead)과 같은 조건: 숨긴 것과 끝난 것은 세지 않는다
                count("""
                        SELECT (SELECT COUNT(*) FROM contest_link l JOIN contest c ON c.id = l.contest_id
                                 WHERE l.fail_count > 0 AND c.hidden_at IS NULL AND c.apply_end_date >= ?)
                             + (SELECT COUNT(*) FROM festival_link l JOIN festival f ON f.id = l.festival_id
                                 WHERE l.fail_count > 0 AND f.hidden_at IS NULL AND COALESCE(f.end_date, f.start_date) >= ?)
                        """, today, today),
                usage,
                // 방문자는 "기록을 남긴 브라우저 수"다. 같은 사람이 기기를 바꾸면 둘로 세고, 저장소를 막은 브라우저는 못 센다
                count("SELECT COUNT(DISTINCT anon_id) FROM usage_event WHERE at >= ?", weekAgo),
                count("SELECT COUNT(DISTINCT anon_id) FROM usage_event"),
                landings.getOrDefault("notify", 0L),
                landings,
                feedback);
    }

    private long count(String sql, Object... params) {
        return jdbc.sql(sql).params(params).query(Long.class).single();
    }
}
