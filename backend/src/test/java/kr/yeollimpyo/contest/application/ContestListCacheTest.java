package kr.yeollimpyo.contest.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import kr.yeollimpyo.contest.application.ContestViews.ContestPage;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Redis가 죽어도 목록은 나와야 한다. 꺼 두면 Redis를 건드리지 않는다. */
class ContestListCacheTest {

    static final ContestSearch ALL = new ContestSearch(null, null, null, null, null, false, null, null, Set.of());
    static final Instant NOW = Instant.parse("2026-12-13T00:00:00Z");
    static final ContestPage PAGE = new ContestPage(List.of(), null, 7);

    @Test
    void whenRedisIsDownTheListStillComesFromTheDatabase() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.opsForValue()).thenThrow(new RedisConnectionFailureException("연결 안 됨"));
        var cache = new ContestListCache(redis, JsonMapper.builder().build(), new SimpleMeterRegistry(), true);
        AtomicInteger loads = new AtomicInteger();

        ContestPage page = cache.firstPage(ALL, ContestSort.DEADLINE, 20, NOW, () -> {
            loads.incrementAndGet();
            return PAGE;
        });
        long count = cache.count(ALL, NOW, () -> 7L);
        cache.invalidate(); // 실패해도 예외가 밖으로 나오지 않는다

        assertThat(page).isEqualTo(PAGE);
        assertThat(count).isEqualTo(7);
        assertThat(loads).hasValue(1);
    }

    @Test
    void whenDisabledItNeverTouchesRedis() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        var cache = new ContestListCache(redis, JsonMapper.builder().build(), new SimpleMeterRegistry(), false);

        assertThat(cache.firstPage(ALL, ContestSort.DEADLINE, 20, NOW, () -> PAGE)).isEqualTo(PAGE);
        assertThat(cache.count(ALL, NOW, () -> 3L)).isEqualTo(3);
        cache.invalidate();

        verifyNoInteractions(redis);
    }

    @Test
    void theKeyIgnoresTheOrderOfFilterValuesButNotTheirContent() {
        var a = new ContestSearch(List.of(kr.yeollimpyo.contest.domain.SchoolLevel.HIGH, kr.yeollimpyo.contest.domain.SchoolLevel.MIDDLE),
                List.of(2L, 1L), null, null, null, false, null, " 로봇 ", Set.of());
        var b = new ContestSearch(List.of(kr.yeollimpyo.contest.domain.SchoolLevel.MIDDLE, kr.yeollimpyo.contest.domain.SchoolLevel.HIGH),
                List.of(1L, 2L), null, null, null, false, null, "로봇", Set.of());
        var c = new ContestSearch(List.of(kr.yeollimpyo.contest.domain.SchoolLevel.HIGH), List.of(1L, 2L), null, null, null,
                false, null, "로봇", Set.of());

        assertThat(ContestListCache.canonical(a)).isEqualTo(ContestListCache.canonical(b));
        assertThat(ContestListCache.canonical(a)).isNotEqualTo(ContestListCache.canonical(c));
        // 검색어에 구분 글자를 넣어 다른 조건인 척할 수 없다(검색어는 맨 끝에 길이와 함께 붙는다)
        var tricky = new ContestSearch(null, null, null, null, null, false, null, "x|age=10", Set.of());
        var honest = new ContestSearch(null, null, null, null, null, false, 10, "x", Set.of());
        assertThat(ContestListCache.canonical(tricky)).isNotEqualTo(ContestListCache.canonical(honest));
    }

    @Test
    void aSearchWithFreeTextIsNeverCachedSoKeysCannotGrowWithoutLimit() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        var cache = new ContestListCache(redis, JsonMapper.builder().build(), new SimpleMeterRegistry(), true);
        var withText = new ContestSearch(null, null, null, null, null, false, null, "로봇", Set.of());

        assertThat(cache.firstPage(withText, ContestSort.DEADLINE, 20, NOW, () -> PAGE)).isEqualTo(PAGE);
        assertThat(cache.count(withText, NOW, () -> 3L)).isEqualTo(3);

        verifyNoInteractions(redis);
    }

    @Test
    void aRepeatedFilterValueGivesTheSameKey() {
        var once = new ContestSearch(List.of(kr.yeollimpyo.contest.domain.SchoolLevel.HIGH), List.of(1L), null, null, null,
                false, null, null, Set.of());
        var twice = new ContestSearch(List.of(kr.yeollimpyo.contest.domain.SchoolLevel.HIGH, kr.yeollimpyo.contest.domain.SchoolLevel.HIGH),
                List.of(1L, 1L), null, null, null, false, null, null, Set.of());

        assertThat(ContestListCache.canonical(twice)).isEqualTo(ContestListCache.canonical(once));
    }
}
