package kr.yeollimpyo.notification.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import kr.yeollimpyo.common.security.CurrentMember;
import kr.yeollimpyo.notification.application.NotificationSettingsService;
import kr.yeollimpyo.notification.application.NotificationSettingsService.Platform;
import kr.yeollimpyo.notification.domain.NotificationSettings;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "알림")
@RestController
@RequestMapping("/api/v1")
public class NotificationController {

    public record SettingsRequest(@NotNull Boolean pushEnabled, @NotNull Boolean emailEnabled, @NotNull Boolean d7,
                                  @NotNull Boolean d3, @NotNull Boolean d1, @NotNull Boolean d0,
                                  @NotNull Boolean festivalEve) {}

    public record DeviceTokenRequest(
            @NotBlank @Size(max = 512) @Pattern(regexp = "[\\x21-\\x7E]+", message = "기기 토큰 형식이 올바르지 않아요.") String token,
            @NotNull Platform platform) {}

    public record DeviceTokenRemoval(@NotBlank @Size(max = 512) String token) {}

    public record UnsubscribeRequest(@NotBlank @Size(max = 100) String token) {}

    private final NotificationSettingsService service;

    public NotificationController(NotificationSettingsService service) {
        this.service = service;
    }

    @Operation(summary = "내 알림 설정", description = "저장한 적이 없으면 기본값을 준다.")
    @GetMapping("/me/notification-settings")
    public NotificationSettings settings(@AuthenticationPrincipal Jwt jwt) {
        return service.get(CurrentMember.id(jwt));
    }

    @Operation(summary = "내 알림 설정 바꾸기")
    @PutMapping("/me/notification-settings")
    public NotificationSettings save(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SettingsRequest body) {
        return service.save(CurrentMember.id(jwt), new NotificationSettings(body.pushEnabled(), body.emailEnabled(),
                body.d7(), body.d3(), body.d1(), body.d0(), body.festivalEve()));
    }

    @Operation(summary = "푸시 받을 기기 등록", description = "같은 토큰을 다시 보내면 마지막 사용 시각만 바뀐다.")
    @PostMapping("/me/device-tokens")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void registerDevice(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody DeviceTokenRequest body) {
        service.registerDevice(CurrentMember.id(jwt), body.token(), body.platform());
    }

    @Operation(summary = "푸시 받을 기기 해제", description = "내 기기 토큰만 지운다. 로그아웃할 때 부른다.")
    @DeleteMapping("/me/device-tokens")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unregisterDevice(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody DeviceTokenRemoval body) {
        service.unregisterDevice(CurrentMember.id(jwt), body.token());
    }

    @Operation(summary = "메일 수신 거부", description = "메일 아래 링크의 값으로 이메일 알림을 끈다. 로그인이 필요 없다.")
    @PostMapping("/notifications/unsubscribe")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unsubscribe(@Valid @RequestBody UnsubscribeRequest body) {
        service.unsubscribe(body.token());
    }
}
