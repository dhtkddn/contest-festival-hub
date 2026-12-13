package kr.yeollimpyo.share;

import io.swagger.v3.oas.annotations.Hidden;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import kr.yeollimpyo.common.error.NotFoundException;
import kr.yeollimpyo.contest.application.ContestQueryService;
import kr.yeollimpyo.contest.application.ContestViews.ContestDetail;
import kr.yeollimpyo.contest.domain.ProgressMode;
import kr.yeollimpyo.festival.application.FestivalQueryService;
import kr.yeollimpyo.festival.application.FestivalViews.FestivalDetail;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 상세 주소(/contests/{id}, /festivals/{id})에 한해 미리보기 정보를 채운 index.html을 준다(ADR-0006).
 * 봇과 사람에게 같은 HTML을 준다. 빌드된 index.html 경로(app.web.index-html)를 줬을 때만 켜진다.
 * 로컬 개발에서는 Vite가 화면을 주므로 꺼져 있다.
 */
@Hidden
@RestController
@ConditionalOnExpression("'${app.web.index-html:}' != ''")
public class SharePreviewController {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter FULL_DAY = DateTimeFormatter.ofPattern("yyyy년 M월 d일(E)", Locale.KOREAN);
    private static final DateTimeFormatter SHORT_DAY = DateTimeFormatter.ofPattern("M월 d일(E)", Locale.KOREAN);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final MediaType HTML = new MediaType("text", "html", StandardCharsets.UTF_8);

    private final ContestQueryService contests;
    private final FestivalQueryService festivals;
    private final Path indexHtml;
    private final String baseUrl;
    private volatile Cached cached;

    private record Cached(FileTime modified, String html) {}

    public SharePreviewController(ContestQueryService contests, FestivalQueryService festivals,
            @Value("${app.web.index-html}") String indexHtml, @Value("${app.web-base-url}") String baseUrl) {
        this.contests = contests;
        this.festivals = festivals;
        this.indexHtml = Path.of(indexHtml);
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    @GetMapping("/contests/{id:\\d{1,18}}")
    public ResponseEntity<String> contest(@PathVariable long id) {
        ContestDetail c;
        try {
            c = contests.detail(id);
        } catch (NotFoundException e) {
            return missing();
        }
        LocalTime endTime = c.applyEndTime() == null ? LocalTime.of(23, 59) : c.applyEndTime();
        String description = c.applyEndDate().format(FULL_DAY)
                + (c.applyEndTime() == null ? "" : " " + endTime.format(TIME)) + " 마감 · 주최 " + c.hostName();

        Map<String, Object> ld = event(c.title(), url("/contests/" + id));
        if (c.applyStart() != null) { // 모르는 시작일은 지어내지 않는다
            ld.put("startDate", c.applyStart().atZoneSameInstant(SEOUL).toOffsetDateTime()
                    .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
        }
        ld.put("endDate", c.applyEndDate().atTime(endTime).atZone(SEOUL).toOffsetDateTime()
                .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
        if (c.progressMode() == ProgressMode.ONLINE || c.progressMode() == ProgressMode.SUBMISSION) {
            ld.put("eventAttendanceMode", "https://schema.org/OnlineEventAttendanceMode");
        }
        ld.put("organizer", Map.of("@type", "Organization", "name", c.hostName()));
        return page(new SharePage.Meta(c.title(), description, url("/contests/" + id), image(), c.isSample(), ld));
    }

    @GetMapping("/festivals/{id:\\d{1,18}}")
    public ResponseEntity<String> festival(@PathVariable long id) {
        FestivalDetail f;
        try {
            f = festivals.detail(id);
        } catch (NotFoundException e) {
            return missing();
        }
        String region = f.sigunguName() == null ? f.sidoName() : f.sidoName() + " " + f.sigunguName();
        String description = period(f.startDate(), f.endDate()) + " · " + region + (f.place() == null ? "" : " " + f.place());

        Map<String, Object> ld = event(f.name(), url("/festivals/" + id));
        ld.put("startDate", f.startDate().toString());
        if (f.endDate() != null) {
            ld.put("endDate", f.endDate().toString());
        }
        ld.put("eventAttendanceMode", "https://schema.org/OfflineEventAttendanceMode");
        Map<String, Object> place = new LinkedHashMap<>();
        place.put("@type", "Place");
        place.put("name", f.place() == null ? region : f.place());
        Map<String, Object> address = new LinkedHashMap<>();
        address.put("@type", "PostalAddress");
        address.put("addressCountry", "KR");
        address.put("addressRegion", f.sidoName());
        String street = f.roadAddress() != null ? f.roadAddress() : f.jibunAddress();
        if (street != null) {
            address.put("streetAddress", street);
        }
        place.put("address", address);
        if (f.latitude() != null && f.longitude() != null) {
            place.put("geo", Map.of("@type", "GeoCoordinates",
                    "latitude", f.latitude().stripTrailingZeros(), "longitude", f.longitude().stripTrailingZeros()));
        }
        ld.put("location", place);
        if (f.organizer() != null) {
            ld.put("organizer", Map.of("@type", "Organization", "name", f.organizer()));
        }
        return page(new SharePage.Meta(f.name(), description, url("/festivals/" + id), image(), f.isSample(), ld));
    }

    private static Map<String, Object> event(String name, String url) {
        Map<String, Object> ld = new LinkedHashMap<>();
        ld.put("@context", "https://schema.org");
        ld.put("@type", "Event");
        ld.put("name", name);
        ld.put("url", url);
        return ld;
    }

    private static String period(LocalDate start, LocalDate end) {
        if (end == null || end.equals(start)) {
            return start.format(FULL_DAY);
        }
        return start.format(FULL_DAY) + " ~ " + end.format(start.getYear() == end.getYear() ? SHORT_DAY : FULL_DAY);
    }

    private ResponseEntity<String> page(SharePage.Meta meta) {
        // 내용이 바뀌면(마감 변경, 숨김) 미리보기도 바로 바뀌어야 해서 오래 저장하지 않게 한다
        return ResponseEntity.ok().contentType(HTML).cacheControl(CacheControl.noCache())
                .body(SharePage.render(template(), meta));
    }

    /** 없는 주소라도 웹 앱은 떠서 "찾을 수 없어요" 화면을 보여 준다. 상태만 404로 알린다. */
    private ResponseEntity<String> missing() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).contentType(HTML).cacheControl(CacheControl.noCache())
                .body(SharePage.notFound(template()));
    }

    /** 배포로 파일이 바뀌면 다시 읽는다. */
    private String template() {
        try {
            FileTime modified = Files.getLastModifiedTime(indexHtml);
            Cached c = cached;
            if (c == null || !c.modified().equals(modified)) {
                c = new Cached(modified, Files.readString(indexHtml, StandardCharsets.UTF_8));
                cached = c;
            }
            return c.html();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private String url(String path) {
        return baseUrl + path;
    }

    private String image() {
        return baseUrl + "/og-image.png";
    }
}
