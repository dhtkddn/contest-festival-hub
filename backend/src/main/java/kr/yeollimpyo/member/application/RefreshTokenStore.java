package kr.yeollimpyo.member.application;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.Set;
import kr.yeollimpyo.common.ratelimit.RateLimiter;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * 리프레시 토큰 보관(ADR-0020). Redis에는 해시만 둔다.
 * 쓸 때마다 새로 내주고, 이미 쓴 토큰이 다시 오면 훔친 것으로 보고 그 회원의 토큰을 전부 지운다.
 */
@Component
public class RefreshTokenStore {

    public static final Duration TTL = Duration.ofDays(14);
    private static final String ACTIVE = "A";
    private static final String USED = "U";
    static final Duration REUSE_GRACE = Duration.ofSeconds(10);

    public record Rotated(long memberId, String newToken) {}

    private final StringRedisTemplate redis;
    private final SecureRandom random = new SecureRandom();

    public RefreshTokenStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public String issue(long memberId) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String hash = RateLimiter.sha256(token);
        redis.opsForValue().set(tokenKey(hash), memberId + ":" + ACTIVE, TTL);
        redis.opsForSet().add(memberKey(memberId), hash);
        redis.expire(memberKey(memberId), TTL);
        return token;
    }

    /** 유효하면 옛 토큰을 "사용됨"으로 바꾸고 새 토큰을 준다. 재사용이면 전부 끊고 빈 값을 준다. */
    public Optional<Rotated> rotate(String token) {
        String key = tokenKey(RateLimiter.sha256(token));
        String current = redis.opsForValue().get(key);
        if (current == null) return Optional.empty();
        long memberId = Long.parseLong(current.substring(0, current.indexOf(':')));
        // 읽고 바꾸기를 한 번에 해서, 같은 토큰이 동시에 두 번 와도 한쪽만 "활성"을 본다
        long nowSeconds = Instant.now().getEpochSecond();
        String previous = redis.opsForValue().getAndSet(key, memberId + ":" + USED + ":" + nowSeconds);
        redis.expire(key, TTL);
        if (previous == null || !previous.endsWith(":" + ACTIVE)) {
            if (previous != null && usedWithinGrace(previous, nowSeconds)) {
                redis.opsForValue().set(key, previous, TTL); // 처음 쓴 시각을 유지한다
                return Optional.empty();
            }
            revokeAll(memberId);
            return Optional.empty();
        }
        return Optional.of(new Rotated(memberId, issue(memberId)));
    }

    /**
     * 탭 두 개가 동시에 재발급을 부르면 늦은 쪽은 방금 쓰인 토큰을 들고 온다.
     * 이때까지 전부 끊으면 정상 사용자가 로그아웃되므로, 몇 초 안의 재사용은 거절만 한다(웹이 새 쿠키로 다시 시도).
     */
    private static boolean usedWithinGrace(String value, long nowSeconds) {
        String[] parts = value.split(":");
        return parts.length == 3 && nowSeconds - Long.parseLong(parts[2]) <= REUSE_GRACE.toSeconds();
    }

    /** 로그아웃: 이 토큰만 지운다. */
    public void revoke(String token) {
        String hash = RateLimiter.sha256(token);
        String current = redis.opsForValue().get(tokenKey(hash));
        if (current == null) return;
        redis.delete(tokenKey(hash));
        redis.opsForSet().remove(memberKey(Long.parseLong(current.substring(0, current.indexOf(':')))), hash);
    }

    /** 재사용 감지, 비밀번호 변경, 탈퇴: 그 회원의 모든 기기를 로그아웃시킨다. */
    public void revokeAll(long memberId) {
        Set<String> hashes = redis.opsForSet().members(memberKey(memberId));
        if (hashes != null) {
            hashes.forEach(h -> redis.delete(tokenKey(h)));
        }
        redis.delete(memberKey(memberId));
    }

    private static String tokenKey(String hash) {
        return "auth:rt:" + hash;
    }

    private static String memberKey(long memberId) {
        return "auth:member:" + memberId;
    }
}
