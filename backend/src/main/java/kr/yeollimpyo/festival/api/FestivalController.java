package kr.yeollimpyo.festival.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import java.time.LocalDate;
import kr.yeollimpyo.common.error.BadRequestException;
import kr.yeollimpyo.festival.application.FestivalCursor;
import kr.yeollimpyo.festival.application.FestivalQueryService;
import kr.yeollimpyo.festival.application.FestivalViews.FestivalDetail;
import kr.yeollimpyo.festival.application.FestivalViews.FestivalPage;
import kr.yeollimpyo.festival.application.FestivalViews.NearbyFestivals;
import kr.yeollimpyo.festival.application.FestivalViews.RegionCounts;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "축제")
@RestController
@RequestMapping("/api/v1/festivals")
public class FestivalController {

    /** 지도 숫자는 몇 분 늦어도 되므로 브라우저와 중간 서버가 잠깐 들고 있게 한다(브리프 9.4). */
    private static final CacheControl COUNTS_CACHE = CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic();

    private final FestivalQueryService service;

    public FestivalController(FestivalQueryService service) {
        this.service = service;
    }

    @Operation(summary = "지역별 축제 수",
            description = "sido가 없으면 시도별, 있으면 그 시도의 시군구별. 축제가 없는 지역도 0으로 나온다. 기간을 안 주면 오늘 이후 전부.")
    @GetMapping("/region-counts")
    public ResponseEntity<RegionCounts> regionCounts(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String sido) {
        return ResponseEntity.ok().cacheControl(COUNTS_CACHE)
                .body(service.regionCounts(service.search(sido, null, from, to)));
    }

    @Operation(summary = "축제 목록", description = "기간과 하루라도 겹치는 축제를 시작일 순으로. 기간을 안 주면 진행 중 + 예정.")
    @GetMapping
    public FestivalPage list(
            @Parameter(description = "시도 코드") @RequestParam(required = false) String sido,
            @Parameter(description = "시군구 코드. sido와 함께") @RequestParam(required = false) String sigungu,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "" + FestivalQueryService.DEFAULT_SIZE) int size) {
        if (size < 1 || size > FestivalQueryService.MAX_SIZE) {
            throw new BadRequestException("size는 1부터 " + FestivalQueryService.MAX_SIZE + "까지입니다.");
        }
        return service.list(service.search(sido, sigungu, from, to), FestivalCursor.decode(cursor), size);
    }

    @Operation(summary = "내 주변 축제", description = "가까운 순 최대 50건. 좌표가 등록된 축제만. 보낸 좌표는 저장하지 않는다.")
    @GetMapping("/nearby")
    public NearbyFestivals nearby(
            @RequestParam double lat,
            @RequestParam double lng,
            @RequestParam(defaultValue = "20") double radiusKm,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        if (!(lat >= -90 && lat <= 90) || !(lng >= -180 && lng <= 180)) {
            throw new BadRequestException("lat은 -90~90, lng는 -180~180입니다.");
        }
        if (!(radiusKm >= 1 && radiusKm <= 100)) {
            throw new BadRequestException("radiusKm는 1부터 100까지입니다.");
        }
        return service.nearby(lat, lng, radiusKm, from, to);
    }

    @Operation(summary = "축제 상세", description = "끝난 축제도 볼 수 있다. 숨긴 축제는 404.")
    @GetMapping("/{id}")
    public FestivalDetail detail(@PathVariable long id) {
        return service.detail(id);
    }
}
