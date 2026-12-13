package kr.yeollimpyo.notification.application;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.OptionalLong;
import kr.yeollimpyo.common.error.ApiException;
import kr.yeollimpyo.common.error.BadRequestException;
import kr.yeollimpyo.notification.domain.NotificationSettings;
import kr.yeollimpyo.notification.infra.NotificationRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** 알림 설정, 기기 토큰, 수신 거부. 대상 회원은 항상 토큰(로그인 토큰 또는 서명된 수신 거부 값)에서 나온다. */
@Service
public class NotificationSettingsService {

    static final int MAX_DEVICE_TOKENS = 10;

    public enum Platform { ANDROID, WEB }

    private final NotificationRepository repository;
    private final UnsubscribeTokens unsubscribeTokens;
    private final Clock clock;

    public NotificationSettingsService(NotificationRepository repository, UnsubscribeTokens unsubscribeTokens,
                                       Clock clock) {
        this.repository = repository;
        this.unsubscribeTokens = unsubscribeTokens;
        this.clock = clock;
    }

    public NotificationSettings get(long memberId) {
        return repository.findSettings(memberId).orElse(NotificationSettings.DEFAULT);
    }

    public NotificationSettings save(long memberId, NotificationSettings settings) {
        repository.saveSettings(memberId, settings, LocalDateTime.now(clock));
        return settings;
    }

    public void registerDevice(long memberId, String token, Platform platform) {
        if (!repository.hasDeviceToken(memberId, token) && repository.countDeviceTokens(memberId) >= MAX_DEVICE_TOKENS) {
            throw new ApiException(HttpStatus.CONFLICT, "DEVICE_LIMIT", "알림을 받는 기기가 너무 많아요. 쓰지 않는 기기에서 로그아웃해 주세요.");
        }
        repository.upsertDeviceToken(memberId, token, platform.name(), LocalDateTime.now(clock));
    }

    public void unregisterDevice(long memberId, String token) {
        repository.deleteDeviceToken(memberId, token);
    }

    /** 메일의 링크로 이메일 알림을 끈다. 이미 탈퇴한 회원이어도 같은 응답을 한다. */
    public void unsubscribe(String token) {
        OptionalLong memberId = unsubscribeTokens.verify(token);
        if (memberId.isEmpty()) {
            throw new BadRequestException("주소가 올바르지 않아요. 메일의 주소를 다시 눌러 주세요.");
        }
        try {
            save(memberId.getAsLong(), get(memberId.getAsLong()).withEmailDisabled());
        } catch (DataIntegrityViolationException e) {
            // 탈퇴한 회원: 끌 것이 없다
        }
    }
}
