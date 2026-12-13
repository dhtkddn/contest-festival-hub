package kr.yeollimpyo.contest.application;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import kr.yeollimpyo.common.ratelimit.RateLimiter;
import kr.yeollimpyo.contest.application.ContestViews.ContestPage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

/**
 * 공모전 목록의 첫 쪽과 건수를 Redis에 잠깐 둔다(ADR-0025). 마감 전날 저녁처럼 모두가 같은 목록을 볼 때 DB를 한 번만 읽는다.
 *
 * <ul>
 *   <li>키에 "지금이 몇 분인지"가 들어간다. 접수 상태와 D-day는 시각으로 계산하므로, 분이 바뀌면 새로 만든다.
 *       마감 시각은 분 단위로 넣으므로 마감된 공모전이 접수 중 목록에 남지 않는다(초까지 넣은 마감 시각은 1분 안에서 늦을 수 있다).</li>
 *   <li>키에 판 번호가 들어간다. 관리자가 공모전을 등록·수정·숨김 하면 판 번호를 올려 앞의 것을 한꺼번에 버린다.</li>
 *   <li>Redis가 안 되면 그냥 DB에서 읽는다. 캐시는 없어도 되는 것이다.</li>
 * </ul>
 */
@Component
public class ContestListCache {

    private static final Logger log = LoggerFactory.getLogger(ContestListCache.class);
    private static final String VERSION_KEY = "cl:ver";
    /** 키에 분이 들어 있어 1분 뒤에는 쓰이지 않는다. 여유를 두고 지운다 */
    private static final Duration TTL = Duration.ofSeconds(90);

    private final StringRedisTemplate redis;
    private final JsonMapper json;
    private final boolean enabled;
    private final Counter hits;
    private final Counter misses;

    public ContestListCache(StringRedisTemplate redis, JsonMapper json, MeterRegistry meters,
            @Value("${app.cache.contest-list.enabled:true}") boolean enabled) {
        this.redis = redis;
        this.json = json;
        this.enabled = enabled;
        this.hits = Counter.builder("contest.list.cache").tag("result", "hit").register(meters);
        this.misses = Counter.builder("contest.list.cache").tag("result", "miss").register(meters);
    }

    /** 첫 쪽(커서 없음) 응답 전체. */
    public ContestPage firstPage(ContestSearch search, ContestSort sort, int size, Instant now, Supplier<ContestPage> load) {
        if (!enabled || !cacheable(search)) return load.get();
        String key = key("p", sort + "|" + size + "|" + canonical(search), now);
        String cached = read(key);
        if (cached != null) {
            try {
                ContestPage page = json.readValue(cached, ContestPage.class);
                hits.increment();
                return page;
            } catch (RuntimeException e) {
                log.warn("목록 캐시를 읽지 못해 다시 만듭니다({})", e.getClass().getSimpleName());
            }
        }
        misses.increment();
        ContestPage page = load.get();
        write(key, () -> json.writeValueAsString(page));
        return page;
    }

    /** 조건에 맞는 전체 건수. 다음 쪽을 넘길 때마다 다시 세지 않게 한다. */
    public long count(ContestSearch search, Instant now, LongSupplier load) {
        if (!enabled || !cacheable(search)) return load.getAsLong();
        String key = key("c", canonical(search), now);
        String cached = read(key);
        if (cached != null) {
            try {
                long n = Long.parseLong(cached);
                hits.increment();
                return n;
            } catch (NumberFormatException e) {
                // 아래에서 다시 센다
            }
        }
        misses.increment();
        long n = load.getAsLong();
        write(key, () -> Long.toString(n));
        return n;
    }

    /** 공모전이 바뀌었다. 트랜잭션 안이면 커밋된 뒤에 버린다(그 전에 버리면 옛 내용이 새 판 번호로 다시 들어갈 수 있다). */
    public void invalidate() {
        if (!enabled) return;
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    bumpVersion();
                }
            });
        } else {
            bumpVersion();
        }
    }

    private void bumpVersion() {
        try {
            redis.opsForValue().increment(VERSION_KEY);
        } catch (RuntimeException e) {
            log.warn("목록 캐시를 버리지 못했습니다. 길어도 1분 뒤에는 새 내용이 나옵니다({})", e.getClass().getSimpleName());
        }
    }

    private String key(String kind, String what, Instant now) {
        String version;
        try {
            version = redis.opsForValue().get(VERSION_KEY);
        } catch (RuntimeException e) {
            return null;
        }
        long minute = now.getEpochSecond() / 60;
        return "cl:" + (version == null ? "0" : version) + ":" + minute + ":" + kind + ":" + RateLimiter.sha256(what);
    }

    private String read(String key) {
        if (key == null) return null;
        try {
            return redis.opsForValue().get(key);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private void write(String key, Supplier<String> value) {
        if (key == null) return;
        try {
            redis.opsForValue().set(key, value.get(), TTL);
        } catch (RuntimeException e) {
            // 못 넣어도 응답은 이미 만들었다
        }
    }

    /**
     * 검색어가 있으면 캐시에 넣지 않는다. 검색어는 아무 글이나 될 수 있어 키가 끝없이 늘고(로그인 없이 부를 수 있는 API다),
     * 같은 검색어가 1분 안에 다시 올 일도 드물다.
     */
    static boolean cacheable(ContestSearch s) {
        return s.q() == null;
    }

    /** 같은 조건이면 값의 순서가 달라도 같은 글이 된다. 검색어는 사용자가 쓴 글이라 길이와 함께 맨 끝에 붙인다. */
    static String canonical(ContestSearch s) {
        return "levels=" + sorted(s.levels()) + "|categories=" + sorted(s.categoryIds())
                + "|participation=" + sorted(s.participation()) + "|modes=" + sorted(s.modes())
                + "|hosts=" + sorted(s.hostTypes()) + "|noRegionLimit=" + s.noRegionLimit() + "|age=" + s.age()
                + "|statuses=" + sorted(List.copyOf(s.statuses()))
                + "|q=" + (s.q() == null ? "-" : s.q().length() + ":" + s.q());
    }

    private static <T extends Comparable<T>> List<T> sorted(List<T> values) {
        return values.stream().distinct().sorted().toList();
    }
}
