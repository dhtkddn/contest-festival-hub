package kr.yeollimpyo.member.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import kr.yeollimpyo.common.config.AppProperties;
import kr.yeollimpyo.common.error.ApiException;
import kr.yeollimpyo.member.application.AuthService;
import kr.yeollimpyo.member.application.AuthService.Session;
import kr.yeollimpyo.member.application.RefreshTokenStore;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "인증")
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    static final String REFRESH_COOKIE = "refresh_token";
    /** 웹이 "로그인한 적 있음"을 알아보는 표시. 값에 비밀이 없어 스크립트가 읽어도 된다. 없으면 웹은 재발급을 부르지 않는다. */
    static final String HINT_COOKIE = "session_hint";
    private static final String COOKIE_PATH = "/api/v1/auth";
    private static final String PASSWORD_SIZE_MESSAGE = "비밀번호는 8~64자로 정해 주세요.";

    public record SignupRequest(
            @NotBlank(message = "이메일을 입력해 주세요.") @Email(message = "이메일 주소 형식을 확인해 주세요.")
            @Size(max = 254, message = "이메일 주소가 너무 길어요.") String email,
            @NotBlank(message = "비밀번호를 입력해 주세요.")
            @Size(min = AuthService.PASSWORD_MIN, max = AuthService.PASSWORD_MAX, message = PASSWORD_SIZE_MESSAGE)
            String password,
            boolean over14,
            boolean agreedToTerms) {}

    public record EmailRequest(
            @NotBlank(message = "이메일을 입력해 주세요.") @Email(message = "이메일 주소 형식을 확인해 주세요.")
            @Size(max = 254, message = "이메일 주소가 너무 길어요.") String email) {}

    public record TokenRequest(@NotBlank(message = "주소가 올바르지 않아요.") @Size(max = 200) String token) {}

    public record LoginRequest(
            @NotBlank(message = "이메일을 입력해 주세요.") @Size(max = 254) String email,
            @NotBlank(message = "비밀번호를 입력해 주세요.") @Size(max = AuthService.PASSWORD_MAX) String password) {}

    public record PasswordResetConfirmRequest(
            @NotBlank(message = "주소가 올바르지 않아요.") @Size(max = 200) String token,
            @NotBlank(message = "새 비밀번호를 입력해 주세요.")
            @Size(min = AuthService.PASSWORD_MIN, max = AuthService.PASSWORD_MAX, message = PASSWORD_SIZE_MESSAGE)
            String newPassword) {}

    /** 리프레시 토큰은 본문에 싣지 않고 쿠키로만 준다. */
    public record TokenResponse(String accessToken, long expiresInSeconds) {}

    private final AuthService service;
    private final AppProperties props;

    public AuthController(AuthService service, AppProperties props) {
        this.service = service;
        this.props = props;
    }

    @Operation(summary = "가입", description = "인증 메일을 보낸다. 이미 가입된 주소여도 같은 응답을 준다.")
    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void signup(@Valid @RequestBody SignupRequest body, HttpServletRequest request) {
        service.signup(body.email(), body.password(), body.over14(), body.agreedToTerms(), request.getRemoteAddr());
    }

    @Operation(summary = "이메일 인증", description = "메일로 받은 토큰을 확인한다.")
    @PostMapping("/email-verifications")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verifyEmail(@Valid @RequestBody TokenRequest body) {
        service.verifyEmail(body.token());
    }

    @Operation(summary = "인증 메일 다시 받기", description = "가입 여부와 관계없이 같은 응답을 준다.")
    @PostMapping("/email-verifications/resend")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void resend(@Valid @RequestBody EmailRequest body, HttpServletRequest request) {
        service.resendVerification(body.email(), request.getRemoteAddr());
    }

    @Operation(summary = "로그인", description = "액세스 토큰은 본문으로, 리프레시 토큰은 HttpOnly 쿠키로 준다.")
    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest body, HttpServletRequest request) {
        return withCookie(service.login(body.email(), body.password(), request.getRemoteAddr()));
    }

    @Operation(summary = "토큰 재발급", description = "쿠키의 리프레시 토큰을 새것으로 바꾼다. 이미 쓴 토큰이면 모든 기기에서 로그아웃된다.")
    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh(
            @CookieValue(name = REFRESH_COOKIE, required = false) @Nullable String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw ApiException.unauthorized("다시 로그인해 주세요.");
        }
        return withCookie(service.refresh(refreshToken));
    }

    @Operation(summary = "로그아웃")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = REFRESH_COOKIE, required = false) @Nullable String refreshToken) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            service.logout(refreshToken);
        }
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString())
                .header(HttpHeaders.SET_COOKIE, hint("", Duration.ZERO).toString())
                .build();
    }

    @Operation(summary = "비밀번호 재설정 메일 받기", description = "가입 여부와 관계없이 같은 응답을 준다.")
    @PostMapping("/password-resets")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void requestPasswordReset(@Valid @RequestBody EmailRequest body, HttpServletRequest request) {
        service.requestPasswordReset(body.email(), request.getRemoteAddr());
    }

    @Operation(summary = "새 비밀번호 정하기", description = "성공하면 모든 기기에서 로그아웃된다.")
    @PostMapping("/password-resets/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmPasswordReset(@Valid @RequestBody PasswordResetConfirmRequest body) {
        service.confirmPasswordReset(body.token(), body.newPassword());
    }

    private ResponseEntity<TokenResponse> withCookie(Session session) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(session.refreshToken(), RefreshTokenStore.TTL).toString())
                .header(HttpHeaders.SET_COOKIE, hint("1", RefreshTokenStore.TTL).toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new TokenResponse(session.accessToken(), session.expiresInSeconds()));
    }

    private ResponseCookie cookie(String value, Duration maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(props.auth().cookieSecure())
                .sameSite("Strict")
                .path(COOKIE_PATH)
                .maxAge(maxAge)
                .build();
    }

    private ResponseCookie hint(String value, Duration maxAge) {
        return ResponseCookie.from(HINT_COOKIE, value)
                .secure(props.auth().cookieSecure())
                .sameSite("Strict")
                .path("/")
                .maxAge(maxAge)
                .build();
    }
}
