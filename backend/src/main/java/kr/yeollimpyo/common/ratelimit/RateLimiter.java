package kr.yeollimpyo.common.ratelimit;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import kr.yeollimpyo.common.error.ApiException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Redis 고정 구간 카운터(ADR-0020). 구간 안에서 limit번을 넘으면 429를 던진다.
 * 키에 이메일 같은 개인 정보가 들어올 수 있어 해시로 바꿔 저장한다.
 */
@Component
public class RateLimiter {

    private final StringRedisTemplate redis;

    public RateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** @param subject 누구의 요청인지(IP, 이메일 등). 원문은 저장하지 않는다 */
    public void check(String action, String subject, int limit, Duration window) {
        String key = "rl:" + action + ":" + sha256(subject);
        Long count = redis.opsForValue().increment(key);
        if (count != null && count == 1) {
            redis.expire(key, window);
        }
        if (count != null && count > limit) {
            Long ttl = redis.getExpire(key);
            if (ttl == null || ttl < 0) { // 만료가 안 걸린 채 남은 키는 여기서 다시 건다
                redis.expire(key, window);
                ttl = window.toSeconds();
            }
            throw ApiException.tooManyRequests(Math.max(1, ttl));
        }
    }

    public static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
