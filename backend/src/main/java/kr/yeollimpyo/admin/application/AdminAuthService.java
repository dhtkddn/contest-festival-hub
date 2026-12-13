package kr.yeollimpyo.admin.application;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import kr.yeollimpyo.admin.infra.AdminRepository;
import kr.yeollimpyo.admin.infra.AdminRepository.AdminRow;
import kr.yeollimpyo.common.config.AppProperties;
import kr.yeollimpyo.common.error.ApiException;
import kr.yeollimpyo.common.ratelimit.RateLimiter;
import kr.yeollimpyo.common.security.AccessTokens;
import kr.yeollimpyo.common.security.CurrentAdmin;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;

/**
 * 관리자 로그인(ADR-0022). 두 단계다.
 * 1) 이메일·비밀번호 → 5분짜리 "확인 중" 토큰(관리자 주소에는 못 쓴다)
 * 2) 그 토큰 + 인증 앱의 6자리 → 30분짜리 관리자 토큰. 재발급은 없고 시간이 지나면 다시 로그인한다.
 */
@Service
public class AdminAuthService {

    public static final Duration SESSION_TTL = Duration.ofMinutes(30);
    static final Duration CHALLENGE_TTL = Duration.ofMinutes(5);
    static final String ROLE_PENDING = "ADMIN_PENDING";
    static final String ROLE_ADMIN = "ADMIN";
    public static final int PASSWORD_MIN = 12;
    private static final int IV_BYTES = 12;

    public record Created(String email, String totpSecretBase32, String otpauthUri) {}

    public record AdminSession(String accessToken, long expiresInSeconds, String email) {}

    private final AdminRepository admins;
    private final PasswordEncoder passwords;
    private final AccessTokens tokens;
    private final RateLimiter rateLimiter;
    private final StringRedisTemplate redis;
    private final AppProperties props;
    private final Clock clock;
    private final byte[] totpKey;
    /** 없는 계정에도 같은 시간이 걸리게 견줄 해시. */
    private final String dummyHash;

    public AdminAuthService(AdminRepository admins, PasswordEncoder passwords, AccessTokens tokens,
                            RateLimiter rateLimiter, StringRedisTemplate redis, AppProperties props, Clock clock) {
        this.admins = admins;
        this.passwords = passwords;
        this.tokens = tokens;
        this.rateLimiter = rateLimiter;
        this.redis = redis;
        this.props = props;
        this.clock = clock;
        this.totpKey = tokens.deriveKey("admin-totp");
        this.dummyHash = passwords.encode("not-a-real-password");
    }

    /** 서버 명령으로만 부른다. 이미 있으면 reset이 true일 때만 비밀번호와 TOTP를 새로 만든다. */
    public Created create(String email, String password, boolean reset) {
        String normalized = normalize(email);
        if (!normalized.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new IllegalArgumentException("이메일 형식이 올바르지 않습니다.");
        }
        if (password == null || password.length() < PASSWORD_MIN) {
            throw new IllegalArgumentException("관리자 비밀번호는 " + PASSWORD_MIN + "자 이상이어야 합니다.");
        }
        if (!reset && admins.findByEmail(normalized).isPresent()) {
            throw new IllegalArgumentException("이미 있는 관리자입니다. 다시 만들려면 --app.admin.reset=true를 주세요.");
        }
        byte[] secret = Totp.newSecret();
        admins.upsert(normalized, passwords.encode(password), encrypt(secret), LocalDateTime.now(clock));
        return new Created(normalized, Totp.base32(secret), Totp.otpauthUri(props.name() + " 관리자", normalized, secret));
    }

    /** @return 2단계에 쓸 "확인 중" 토큰 */
    public String login(String email, String password, String ip) {
        String normalized = normalize(email);
        rateLimiter.check("admin-login-ip", ip, 10, Duration.ofMinutes(10));
        rateLimiter.check("admin-login-email", normalized, 10, Duration.ofMinutes(10));
        Optional<AdminRow> admin = admins.findByEmail(normalized);
        boolean ok = passwords.matches(password, admin.map(AdminRow::passwordHash).orElse(dummyHash));
        if (admin.isEmpty() || !ok) {
            throw ApiException.unauthorized("이메일이나 비밀번호가 맞지 않아요.");
        }
        return tokens.issue(CurrentAdmin.subject(admin.get().id()), ROLE_PENDING, CHALLENGE_TTL);
    }

    public AdminSession verifyTotp(String challengeToken, String code) {
        long adminId = pendingAdminId(challengeToken);
        rateLimiter.check("admin-totp", String.valueOf(adminId), 5, Duration.ofMinutes(10));
        AdminRow admin = admins.findById(adminId).orElseThrow(() -> ApiException.unauthorized("다시 로그인해 주세요."));
        long step = Totp.matchingStep(decrypt(admin.totpSecretEnc()), code, clock.instant().getEpochSecond());
        if (step < 0) {
            throw ApiException.unauthorized("인증 번호가 맞지 않아요.");
        }
        // 한 번 쓴 번호는 그 칸이 끝날 때까지 다시 받지 않는다(어깨 너머로 본 번호 재사용 방지)
        Boolean first = redis.opsForValue().setIfAbsent("admin:totp:" + adminId + ":" + step, "1", Duration.ofSeconds(120));
        if (!Boolean.TRUE.equals(first)) {
            throw ApiException.unauthorized("이미 쓴 인증 번호예요. 새 번호가 나오면 다시 넣어 주세요.");
        }
        admins.markLogin(adminId, LocalDateTime.now(clock));
        return new AdminSession(tokens.issue(CurrentAdmin.subject(adminId), ROLE_ADMIN, SESSION_TTL),
                SESSION_TTL.toSeconds(), admin.email());
    }

    private long pendingAdminId(String challengeToken) {
        try {
            Jwt jwt = tokens.decoder().decode(challengeToken);
            if (!ROLE_PENDING.equals(jwt.getClaimAsString("role"))) throw new JwtException("role");
            return CurrentAdmin.id(jwt);
        } catch (JwtException | IllegalStateException | NumberFormatException e) {
            throw ApiException.unauthorized("시간이 지났어요. 다시 로그인해 주세요.");
        }
    }

    private static String normalize(String email) {
        return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    }

    private String encrypt(byte[] secret) {
        try {
            byte[] iv = new byte[IV_BYTES];
            new SecureRandom().nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(totpKey, "AES"), new GCMParameterSpec(128, iv));
            byte[] encrypted = cipher.doFinal(secret);
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private byte[] decrypt(String stored) {
        try {
            byte[] all = Base64.getDecoder().decode(stored);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(totpKey, "AES"), new GCMParameterSpec(128, all, 0, IV_BYTES));
            return cipher.doFinal(all, IV_BYTES, all.length - IV_BYTES);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            // 서버 비밀 키(AUTH_JWT_SECRET)가 바뀌면 풀 수 없다. 관리자를 다시 만들어야 한다
            throw ApiException.unauthorized("관리자 인증 정보를 읽지 못했어요. 서버에서 관리자를 다시 만들어 주세요.");
        }
    }
}
