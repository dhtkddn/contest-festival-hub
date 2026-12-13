package kr.yeollimpyo.festival.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import kr.yeollimpyo.common.error.BadRequestException;
import kr.yeollimpyo.common.error.NotFoundException;
import kr.yeollimpyo.festival.application.FestivalViews.FestivalDetail;
import kr.yeollimpyo.festival.application.FestivalViews.FestivalPage;
import kr.yeollimpyo.festival.application.FestivalViews.FestivalSummary;
import kr.yeollimpyo.festival.application.FestivalViews.NearbyFestival;
import kr.yeollimpyo.festival.application.FestivalViews.NearbyFestivals;
import kr.yeollimpyo.festival.application.FestivalViews.RegionCount;
import kr.yeollimpyo.festival.application.FestivalViews.RegionCounts;
import kr.yeollimpyo.festival.application.FestivalViews.RegionLevel;
import kr.yeollimpyo.festival.domain.FestivalPeriod;
import kr.yeollimpyo.festival.infra.FestivalQueryRepository;
import kr.yeollimpyo.festival.infra.FestivalQueryRepository.FestivalRow;
import kr.yeollimpyo.region.application.RegionDirectory;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class FestivalQueryService {

    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 50;
    public static final int NEARBY_LIMIT = 50;

    private static final double EARTH_RADIUS_KM = 6371.0088;
    /** 거리 계산과 같은 지구 반지름으로 구해야 상자가 반경보다 작아지지 않는다. */
    private static final double KM_PER_LAT_DEGREE = EARTH_RADIUS_KM * Math.PI / 180;

    private final FestivalQueryRepository repository;
    private final RegionDirectory regions;
    private final Clock clock;

    public FestivalQueryService(FestivalQueryRepository repository, RegionDirectory regions, Clock clock) {
        this.repository = repository;
        this.regions = regions;
        this.clock = clock;
    }

    /** 조건을 확인해 만든다. from이 없으면 오늘(한국 날짜): "진행 중 + 예정". */
    public FestivalSearch search(@Nullable String sido, @Nullable String sigungu,
                                 @Nullable LocalDate from, @Nullable LocalDate to) {
        LocalDate start = from == null ? LocalDate.now(clock) : from;
        if (to != null && to.isBefore(start)) {
            throw new BadRequestException("to는 from보다 앞설 수 없습니다.");
        }
        if (sigungu != null && sido == null) {
            throw new BadRequestException("sigungu는 sido와 함께 보냅니다.");
        }
        if (sido != null && !regions.isSido(sido)) {
            throw new BadRequestException("모르는 시도 코드입니다.");
        }
        if (sigungu != null && !regions.isSigunguOf(sigungu, sido)) {
            throw new BadRequestException("그 시도에 없는 시군구 코드입니다.");
        }
        return new FestivalSearch(sido, sigungu, start, to);
    }

    public RegionCounts regionCounts(FestivalSearch s) {
        if (s.sido() == null) {
            List<RegionCount> counts = repository.countBySido(s.from(), s.to());
            return new RegionCounts(s.from(), s.to(), RegionLevel.SIDO, null, sum(counts), 0, counts);
        }
        List<RegionCount> counts = repository.countBySigungu(s.sido(), s.from(), s.to());
        long unknown = repository.countWithoutSigungu(s.sido(), s.from(), s.to());
        return new RegionCounts(s.from(), s.to(), RegionLevel.SIGUNGU, s.sido(), sum(counts) + unknown, unknown, counts);
    }

    public FestivalPage list(FestivalSearch search, @Nullable FestivalCursor after, int size) {
        LocalDate today = LocalDate.now(clock);
        List<FestivalRow> rows = repository.findPage(search, after, size + 1);
        boolean hasNext = rows.size() > size;
        List<FestivalRow> page = hasNext ? rows.subList(0, size) : rows;
        String next = hasNext ? new FestivalCursor(page.getLast().startDate(), page.getLast().id()).encode() : null;
        return new FestivalPage(page.stream().map(r -> summary(r, today)).toList(), next, repository.count(search));
    }

    /**
     * 가까운 순. 좌표는 이 계산에만 쓰고 저장하거나 로그에 남기지 않는다(FE-06).
     * 먼저 네모 범위로 거르고(색인 사용) 정확한 거리는 여기서 잰다.
     */
    public NearbyFestivals nearby(double lat, double lng, double radiusKm,
                                  @Nullable LocalDate from, @Nullable LocalDate to) {
        FestivalSearch s = search(null, null, from, to);
        LocalDate today = LocalDate.now(clock);
        double dLat = radiusKm / KM_PER_LAT_DEGREE;
        double dLng = radiusKm / (KM_PER_LAT_DEGREE * Math.max(0.01, Math.cos(Math.toRadians(lat))));
        List<NearbyFestival> items = repository
                .findInBox(lat - dLat, lat + dLat, lng - dLng, lng + dLng, s.from(), s.to()).stream()
                .map(r -> nearby(r, today, distanceKm(lat, lng, r.latitude().doubleValue(), r.longitude().doubleValue())))
                .filter(n -> n.distanceKm() <= radiusKm)
                .sorted(Comparator.comparingDouble(NearbyFestival::distanceKm).thenComparingLong(NearbyFestival::id))
                .limit(NEARBY_LIMIT)
                .toList();
        return new NearbyFestivals(items);
    }

    /** 주어진 순서대로 요약을 만든다. 숨겼거나 없는 번호는 빠진다(찜 목록용, 끝난 것도 포함). */
    public List<FestivalSummary> summariesByIds(List<Long> ids) {
        LocalDate today = LocalDate.now(clock);
        Map<Long, FestivalRow> byId = new HashMap<>();
        repository.findVisibleByIds(ids).forEach(r -> byId.put(r.id(), r));
        return ids.stream().map(byId::get).filter(r -> r != null).map(r -> summary(r, today)).toList();
    }

    public boolean existsVisible(long id) {
        return repository.findVisible(id).isPresent();
    }

    public FestivalDetail detail(long id) {
        FestivalRow r = repository.findVisible(id).orElseThrow(() -> new NotFoundException("축제를 찾을 수 없습니다."));
        LocalDate today = LocalDate.now(clock);
        FestivalPeriod period = new FestivalPeriod(r.startDate(), r.endDate());
        return new FestivalDetail(r.id(), r.name(), r.sidoCode(), r.sidoName(), r.sigunguCode(), r.sigunguName(),
                r.place(), r.roadAddress(), r.jibunAddress(), r.latitude(), r.longitude(),
                r.startDate(), r.endDate(), period.statusOn(today), period.daysUntilStart(today),
                r.openingHours(), r.fee(), r.contact(), r.organizer(), r.note(), r.source(), r.sourceUrl(),
                r.lastVerifiedOn(), r.sample(), repository.links(id));
    }

    /** 두 좌표 사이 거리(km, 하버사인). */
    static double distanceKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLng / 2), 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.sqrt(a));
    }

    private static long sum(List<RegionCount> counts) {
        return counts.stream().mapToLong(RegionCount::count).sum();
    }

    private static FestivalSummary summary(FestivalRow r, LocalDate today) {
        FestivalPeriod period = new FestivalPeriod(r.startDate(), r.endDate());
        return new FestivalSummary(r.id(), r.name(), r.sidoCode(), r.sidoName(), r.sigunguCode(), r.sigunguName(),
                r.place(), r.startDate(), r.endDate(), period.statusOn(today), period.daysUntilStart(today), r.sample());
    }

    private static NearbyFestival nearby(FestivalRow r, LocalDate today, double distanceKm) {
        FestivalPeriod period = new FestivalPeriod(r.startDate(), r.endDate());
        return new NearbyFestival(r.id(), r.name(), r.sidoCode(), r.sidoName(), r.sigunguCode(), r.sigunguName(),
                r.place(), r.startDate(), r.endDate(), period.statusOn(today), period.daysUntilStart(today), r.sample(),
                r.latitude(), r.longitude(), Math.round(distanceKm * 10) / 10.0);
    }
}
