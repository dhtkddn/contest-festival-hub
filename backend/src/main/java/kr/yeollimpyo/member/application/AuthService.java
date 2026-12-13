package kr.yeollimpyo.member.application;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;
import kr.yeollimpyo.common.error.ApiException;
import kr.yeollimpyo.common.error.BadRequestException;
import kr.yeollimpyo.common.ratelimit.RateLimiter;
import kr.yeollimpyo.common.security.AccessTokens;
import kr.yeollimpyo.member.infra.MemberRepository;
import kr.yeollimpyo.member.infra.MemberRepository.MemberRow;
import kr.yeollimpyo.member.infra.MemberRepository.TokenPurpose;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 가입, 이메일 인증, 로그인, 토큰 재발급, 비밀번호 재설정(ADR-0020).
 * 가입 여부를 응답으로 드러내지 않는다: 가입·재발송·재설정 요청은 항상 같은 결과를 낸다.
 */
@Service
public class AuthService {

    static final Duration VERIFY_TTL = Duration.ofHours(24);
    static final Duration RESET_TTL = Duration.ofMinutes(30);
    public static final int PASSWORD_MIN = 8;
    public static final int PASSWORD_MAX = 64;

    public record Session(String accessToken, long expiresInSeconds, String refreshToken) {}

    private final MemberRepository members;
    private final RefreshTokenStore refreshTokens;
    private final AccessTokens accessTokens;
    private final PasswordEncoder passwords;
    private final RateLimiter rateLimiter;
    private final AuthMails mails;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    /** 없는 계정으로 로그인해도 해시 비교 시간을 똑같이 쓰기 위한 값 */
    private final String dummyHash;

    public AuthService(MemberRepository members, RefreshTokenStore refreshTokens, AccessTokens accessTokens,
                       PasswordEncoder passwords, RateLimiter rateLimiter, AuthMails mails,
                       TransactionTemplate tx, Clock clock) {
        this.members = members;
        this.refreshTokens = refreshTokens;
        this.accessTokens = accessTokens;
        this.passwords = passwords;
        this.rateLimiter = rateLimiter;
        this.mails = mails;
        this.tx = tx;
        this.clock = clock;
        this.dummyHash = passwords.encode("no-such-member");
    }

    // ---- 가입과 이메일 인증 ----

    public void signup(String rawEmail, String password, boolean over14, boolean agreedToTerms, String ip) {
        rateLimiter.check("signup-ip", ip, 5, Duration.ofHours(1));
        if (!over14) {
            throw new BadRequestException("만 14세 이상만 가입할 수 있어요.");
        }
        if (!agreedToTerms) {
            throw new BadRequestException("이용약관과 개인정보 처리방침에 동의해 주세요.");
        }
        String email = normalize(rawEmail);
        String hash = passwords.encode(password); // 이미 가입된 주소여도 같은 시간을 쓴다
        Optional<MemberRow> existing = members.findByEmail(email);
        if (existing.isPresent()) {
            notifyExisting(existing.get());
            return;
        }
        String token = newToken();
        try {
            tx.executeWithoutResult(status -> {
                LocalDateTime now = LocalDateTime.now(clock);
                long id = members.insert(email, hash, now);
                members.insertToken(id, TokenPurpose.EMAIL_VERIFY, RateLimiter.sha256(token), now.plus(VERIFY_TTL), now);
            });
        } catch (DuplicateKeyException e) { // 같은 주소가 동시에 두 번 들어온 경우
            members.findByEmail(email).ifPresent(this::notifyExisting);
            return;
        }
        mails.verification(email, token);
    }

    private void notifyExisting(MemberRow member) {
        if (member.verified()) {
            mails.alreadyRegistered(member.email());
        } else {
            sendVerification(member);
        }
    }

    public void resendVerification(String rawEmail, String ip) {
        String email = normalize(rawEmail);
        rateLimiter.check("resend-ip", ip, 10, Duration.ofHours(1));
        rateLimiter.check("resend-email", email, 3, Duration.ofHours(1));
        members.findByEmail(email).filter(m -> !m.verified()).ifPresent(this::sendVerification);
    }

    private void sendVerification(MemberRow member) {
        String token = newToken();
        tx.executeWithoutResult(status -> {
            LocalDateTime now = LocalDateTime.now(clock);
            members.invalidateTokens(member.id(), TokenPurpose.EMAIL_VERIFY, now);
            members.insertToken(member.id(), TokenPurpose.EMAIL_VERIFY, RateLimiter.sha256(token),
                    now.plus(VERIFY_TTL), now);
        });
        mails.verification(member.email(), token);
    }

    public void verifyEmail(String token) {
        LocalDateTime now = LocalDateTime.now(clock);
        long memberId = members.consumeToken(RateLimiter.sha256(token), TokenPurpose.EMAIL_VERIFY, now)
                .orElseThrow(AuthService::invalidToken);
        members.markVerified(memberId, now);
    }

    // ---- 로그인과 세션 ----

    public Session login(String rawEmail, String password, String ip) {
        String email = normalize(rawEmail);
        rateLimiter.check("login", ip + "|" + email, 10, Duration.ofMinutes(10));
        Optional<MemberRow> found = members.findByEmail(email);
        boolean matches = passwords.matches(password, found.map(MemberRow::passwordHash).orElse(dummyHash));
        if (found.isEmpty() || !matches) {
            throw ApiException.unauthorized("이메일 또는 비밀번호가 맞지 않아요.");
        }
        MemberRow member = found.get();
        if (!member.verified()) { // 비밀번호가 맞은 본인에게만 알려 준다
            throw new ApiException(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED",
                    "이메일 인증이 아직 끝나지 않았어요. 메일함을 확인해 주세요.");
        }
        return session(member.id(), member.role(), refreshTokens.issue(member.id()));
    }

    public Session refresh(String refreshToken) {
        RefreshTokenStore.Rotated rotated = refreshTokens.rotate(refreshToken)
                .orElseThrow(() -> ApiException.unauthorized("다시 로그인해 주세요."));
        MemberRow member = members.findById(rotated.memberId()).orElseThrow(() -> {
            refreshTokens.revokeAll(rotated.memberId()); // 탈퇴한 회원의 토큰이 남아 있던 경우
            return ApiException.unauthorized("다시 로그인해 주세요.");
        });
        return session(member.id(), member.role(), rotated.newToken());
    }

    public void logout(String refreshToken) {
        refreshTokens.revoke(refreshToken);
    }

    private Session session(long memberId, String role, String refreshToken) {
        return new Session(accessTokens.issue(memberId, role), AccessTokens.TTL.toSeconds(), refreshToken);
    }

    // ---- 비밀번호 재설정 ----

    public void requestPasswordReset(String rawEmail, String ip) {
        String email = normalize(rawEmail);
        rateLimiter.check("reset-ip", ip, 10, Duration.ofHours(1));
        rateLimiter.check("reset-email", email, 3, Duration.ofHours(1));
        members.findByEmail(email).ifPresent(member -> {
            String token = newToken();
            tx.executeWithoutResult(status -> {
                LocalDateTime now = LocalDateTime.now(clock);
                members.invalidateTokens(member.id(), TokenPurpose.PASSWORD_RESET, now);
                members.insertToken(member.id(), TokenPurpose.PASSWORD_RESET, RateLimiter.sha256(token),
                        now.plus(RESET_TTL), now);
            });
            mails.passwordReset(member.email(), token);
        });
    }

    public void confirmPasswordReset(String token, String newPassword) {
        String hash = passwords.encode(newPassword);
        Long memberId = tx.execute(status -> {
            LocalDateTime now = LocalDateTime.now(clock);
            long id = members.consumeToken(RateLimiter.sha256(token), TokenPurpose.PASSWORD_RESET, now)
                    .orElseThrow(AuthService::invalidToken);
            members.updatePassword(id, hash);
            // 메일을 받았다는 것이 주소 확인이므로, 인증 전이었다면 함께 인증으로 본다
            members.markVerified(id, now);
            return id;
        });
        refreshTokens.revokeAll(memberId); // 모든 기기에서 로그아웃
    }

    // ---- 공통 ----

    private static ApiException invalidToken() {
        return new ApiException(HttpStatus.BAD_REQUEST, "TOKEN_INVALID",
                "주소가 만료되었거나 이미 사용되었어요. 메일을 다시 받아 주세요.");
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
