package kr.yeollimpyo.member.application;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;
import kr.yeollimpyo.common.error.ApiException;
import kr.yeollimpyo.common.error.BadRequestException;
import kr.yeollimpyo.common.ratelimit.RateLimiter;
import kr.yeollimpyo.common.security.AccessTokens;
import kr.yeollimpyo.member.infra.MemberRepository;
import kr.yeollimpyo.member.infra.MemberRepository.ConsumedToken;
import kr.yeollimpyo.member.infra.MemberRepository.MemberRow;
import kr.yeollimpyo.member.infra.MemberRepository.TokenPurpose;
import org.jspecify.annotations.Nullable;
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
        // 가입 여부와 관계없이 센다(응답으로 가입 여부가 드러나지 않는다). 한 주소로 메일을 계속 보내게 하는 것을 막는다
        rateLimiter.check("signup-email", email, 3, Duration.ofHours(1));
        String hash = passwords.encode(password); // 이미 가입된 주소여도 같은 시간을 쓴다
        Optional<MemberRow> existing = members.findByEmail(email);
        if (existing.isPresent()) {
            notifyExisting(existing.get(), hash);
            return;
        }
        String token = RandomTokens.next();
        try {
            tx.executeWithoutResult(status -> {
                LocalDateTime now = LocalDateTime.now(clock);
                long id = members.insert(email, hash, now);
                members.insertToken(id, TokenPurpose.EMAIL_VERIFY, RateLimiter.sha256(token), now.plus(VERIFY_TTL), now, hash);
            });
        } catch (DuplicateKeyException e) { // 같은 주소가 동시에 두 번 들어온 경우
            members.findByEmail(email).ifPresent(m -> notifyExisting(m, hash));
            return;
        }
        mails.verification(email, token);
    }

    /**
     * 이미 있는 주소로 가입이 들어왔을 때. 인증 전이라면 누가 먼저 넣어 둔 행인지 알 수 없으므로
     * 행의 비밀번호는 건드리지 않고, 이번 요청의 비밀번호를 새 인증 메일에 묶어 둔다.
     * 주소의 주인이 자기가 받은 메일을 누르면 자기 비밀번호가 적용된다(남이 먼저 가입해 두는 공격을 막는다).
     */
    private void notifyExisting(MemberRow member, String passwordHash) {
        if (member.verified()) {
            mails.alreadyRegistered(member.email());
        } else {
            sendVerification(member, passwordHash);
        }
    }

    public void resendVerification(String rawEmail, String ip) {
        String email = normalize(rawEmail);
        rateLimiter.check("resend-ip", ip, 10, Duration.ofHours(1));
        rateLimiter.check("resend-email", email, 3, Duration.ofHours(1));
        members.findByEmail(email).filter(m -> !m.verified()).ifPresent(m ->
                sendVerification(m, members.latestPendingPasswordHash(m.id()).orElse(null)));
    }

    /** 앞서 보낸 인증 메일은 그대로 둔다(각자 자기 비밀번호를 갖고 있다). 인증이 끝나면 한꺼번에 못 쓰게 한다. */
    private void sendVerification(MemberRow member, @Nullable String passwordHash) {
        String token = RandomTokens.next();
        LocalDateTime now = LocalDateTime.now(clock);
        members.insertToken(member.id(), TokenPurpose.EMAIL_VERIFY, RateLimiter.sha256(token), now.plus(VERIFY_TTL), now,
                passwordHash);
        mails.verification(member.email(), token);
    }

    public void verifyEmail(String token) {
        tx.executeWithoutResult(status -> {
            LocalDateTime now = LocalDateTime.now(clock);
            ConsumedToken consumed = members.consumeToken(RateLimiter.sha256(token), TokenPurpose.EMAIL_VERIFY, now)
                    .orElseThrow(AuthService::invalidToken);
            if (consumed.pendingPasswordHash() != null) {
                members.updatePassword(consumed.memberId(), consumed.pendingPasswordHash());
            }
            members.markVerified(consumed.memberId(), now);
            members.invalidateTokens(consumed.memberId(), TokenPurpose.EMAIL_VERIFY, now);
        });
    }

    // ---- 로그인과 세션 ----

    public Session login(String rawEmail, String password, String ip) {
        String email = normalize(rawEmail);
        rateLimiter.check("login", ip + "|" + email, 10, Duration.ofMinutes(10));
        // 주소를 바꿔 가며 한 계정을 두드리는 것도 막는다
        rateLimiter.check("login-email", email, 20, Duration.ofMinutes(10));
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
        members.findByEmail(email).ifPresent(member ->
                mails.passwordReset(member.email(), replaceToken(member.id(), TokenPurpose.PASSWORD_RESET, RESET_TTL)));
    }

    public void confirmPasswordReset(String token, String newPassword) {
        String hash = passwords.encode(newPassword);
        Long memberId = tx.execute(status -> {
            LocalDateTime now = LocalDateTime.now(clock);
            long id = members.consumeToken(RateLimiter.sha256(token), TokenPurpose.PASSWORD_RESET, now)
                    .orElseThrow(AuthService::invalidToken).memberId();
            members.updatePassword(id, hash);
            // 메일을 받았다는 것이 주소 확인이므로, 인증 전이었다면 함께 인증으로 본다
            members.markVerified(id, now);
            members.invalidateTokens(id, TokenPurpose.EMAIL_VERIFY, now);
            return id;
        });
        refreshTokens.revokeAll(memberId); // 모든 기기에서 로그아웃
    }

    // ---- 공통 ----

    /** 같은 용도의 안 쓴 토큰을 못 쓰게 하고 새 토큰을 저장한다. 메일에 넣을 원문을 돌려준다. */
    private String replaceToken(long memberId, TokenPurpose purpose, Duration ttl) {
        String token = RandomTokens.next();
        tx.executeWithoutResult(status -> {
            LocalDateTime now = LocalDateTime.now(clock);
            members.invalidateTokens(memberId, purpose, now);
            members.insertToken(memberId, purpose, RateLimiter.sha256(token), now.plus(ttl), now, null);
        });
        return token;
    }

    private static ApiException invalidToken() {
        return new ApiException(HttpStatus.BAD_REQUEST, "TOKEN_INVALID",
                "주소가 만료되었거나 이미 사용되었어요. 메일을 다시 받아 주세요.");
    }

    static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
