package kr.yeollimpyo.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import kr.yeollimpyo.admin.application.AdminAuthService;
import kr.yeollimpyo.admin.application.AdminAuthService.AdminSession;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "관리자 로그인")
@RestController
@RequestMapping("/api/v1/admin/auth")
public class AdminAuthController {

    public record LoginRequest(@NotBlank @Size(max = 254) String email, @NotBlank @Size(max = 200) String password) {}

    public record Challenge(String challengeToken) {}

    public record TotpRequest(@NotBlank @Size(max = 2000) String challengeToken, @NotBlank @Size(max = 10) String code) {}

    private final AdminAuthService service;

    public AdminAuthController(AdminAuthService service) {
        this.service = service;
    }

    @Operation(summary = "관리자 로그인 1단계", description = "이메일과 비밀번호. 2단계에 쓸 5분짜리 값을 준다.")
    @PostMapping("/login")
    public Challenge login(@Valid @RequestBody LoginRequest body, HttpServletRequest request) {
        return new Challenge(service.login(body.email(), body.password(), request.getRemoteAddr()));
    }

    @Operation(summary = "관리자 로그인 2단계", description = "인증 앱의 6자리 번호. 30분짜리 관리자 토큰을 준다.")
    @PostMapping("/totp")
    public AdminSession totp(@Valid @RequestBody TotpRequest body) {
        return service.verifyTotp(body.challengeToken(), body.code().strip());
    }
}
