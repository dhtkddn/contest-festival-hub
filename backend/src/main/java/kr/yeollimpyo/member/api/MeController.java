package kr.yeollimpyo.member.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import kr.yeollimpyo.common.security.CurrentMember;
import kr.yeollimpyo.contest.domain.SchoolLevel;
import kr.yeollimpyo.member.application.AuthService;
import kr.yeollimpyo.member.application.MemberService;
import kr.yeollimpyo.member.application.MemberService.Me;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "내 정보")
@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    public record ProfileRequest(
            @Nullable @Size(max = 50, message = "닉네임이 너무 길어요.") String nickname,
            @Nullable SchoolLevel schoolLevel,
            @NotNull(message = "관심 분야 목록이 필요해요.") @Size(max = 100) List<Long> interestCategoryIds,
            @NotNull(message = "관심 지역 목록이 필요해요.") @Size(max = 50) List<String> interestRegionCodes) {}

    public record WithdrawRequest(
            @NotBlank(message = "비밀번호를 입력해 주세요.") @Size(max = AuthService.PASSWORD_MAX) String password) {}

    private final MemberService service;

    public MeController(MemberService service) {
        this.service = service;
    }

    @Operation(summary = "내 정보")
    @GetMapping
    public Me me(@AuthenticationPrincipal Jwt jwt) {
        return service.me(CurrentMember.id(jwt));
    }

    @Operation(summary = "내 정보 고치기", description = "보낸 값으로 전부 바꾼다. 비우려면 null이나 빈 목록을 보낸다.")
    @PutMapping
    public Me update(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ProfileRequest body) {
        return service.update(CurrentMember.id(jwt), body.nickname(), body.schoolLevel(),
                body.interestCategoryIds(), body.interestRegionCodes());
    }

    @Operation(summary = "탈퇴", description = "비밀번호를 다시 확인하고 개인 정보를 바로 지운다.")
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void withdraw(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody WithdrawRequest body) {
        service.withdraw(CurrentMember.id(jwt), body.password());
    }
}
