package kr.yeollimpyo.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import kr.yeollimpyo.common.config.AppProperties;
import kr.yeollimpyo.common.push.NoopPushSender;
import kr.yeollimpyo.common.push.PushPort;
import kr.yeollimpyo.common.security.AccessTokens;
import kr.yeollimpyo.notification.application.DailyNotificationService;
import kr.yeollimpyo.notification.application.DailyNotificationService.Result;
import kr.yeollimpyo.notification.application.UnsubscribeTokens;
import kr.yeollimpyo.notification.domain.NotificationSettings;
import kr.yeollimpyo.notification.infra.NotificationRepository;
import kr.yeollimpyo.notification.infra.NotificationRepository.Candidate;
import org.junit.jupiter.api.Test;
import org.springframework.dao.TransientDataAccessResourceException;

/** DB가 중간에 실패하는 경우. 실제 DB로는 만들기 어려워 저장소를 가짜로 바꿔 확인한다. */
class DailyNotificationServiceTest {

    static final LocalDateTime NINE = LocalDateTime.parse("2026-12-13T09:00:00");

    final NotificationRepository repository = mock(NotificationRepository.class);
    final List<String> sentTo = new ArrayList<>();
    final AppProperties props = new AppProperties("열림표", kr.yeollimpyo.common.config.AppEnvironment.LOCAL, null,
            "http://localhost:5173", new AppProperties.AuthProperties("", true), new AppProperties.MailProperties("a@b", "열림표"));
    final DailyNotificationService service = new DailyNotificationService(repository,
            (to, subject, text) -> sentTo.add(to), new NoopPushSender(),
            new UnsubscribeTokens(new AccessTokens(props)), props);

    static Candidate tomorrow(long memberId, String email) {
        return new Candidate(memberId, email, NotificationSettings.DEFAULT, "CONTEST", 10, "내일 공모전",
                LocalDate.parse("2026-12-14"), null);
    }

    @Test
    void aMailThatWasSentIsNeverMarkedFailedEvenIfRecordingItFails() {
        when(repository.contestCandidates(any())).thenReturn(List.of(tomorrow(1, "a@example.org")));
        when(repository.claim(anyString(), anyLong(), any(), any(), anyString(), anyLong(), anyString(), any())).thenReturn(true);
        doThrow(new TransientDataAccessResourceException("DB 끊김")).when(repository).mark(any(), eq(true));

        Result result = service.run(NINE);

        assertThat(sentTo).containsExactly("a@example.org");
        assertThat(result.mails()).isEqualTo(1);
        verify(repository, never()).mark(any(), eq(false)); // FAILED로 적으면 다음 실행이 같은 메일을 또 보낸다
    }

    @Test
    void aDatabaseErrorForOneMemberDoesNotStopTheOthers() {
        when(repository.contestCandidates(any()))
                .thenReturn(List.of(tomorrow(1, "a@example.org"), tomorrow(2, "b@example.org")));
        when(repository.claim(anyString(), eq(1L), any(), any(), anyString(), anyLong(), anyString(), any()))
                .thenThrow(new TransientDataAccessResourceException("DB 끊김"));
        when(repository.claim(anyString(), eq(2L), any(), any(), anyString(), anyLong(), anyString(), any())).thenReturn(true);

        Result result = service.run(NINE);

        assertThat(sentTo).containsExactly("b@example.org");
        assertThat(result.mails()).isEqualTo(1);
        verify(repository).mark(any(), anyBoolean());
    }

    /** 푸시가 어느 화면 경로를 달고 나갔는지 적어 두는 가짜 */
    static class RecordingPush implements PushPort {
        final List<String> links = new ArrayList<>();

        @Override
        public boolean configured() {
            return true;
        }

        @Override
        public List<String> send(List<String> tokens, String title, String body, String link) {
            links.add(link);
            return List.of();
        }
    }

    private RecordingPush runWithPush(List<Candidate> candidates) {
        RecordingPush push = new RecordingPush();
        when(repository.contestCandidates(any())).thenReturn(candidates);
        when(repository.deviceTokens(anyLong())).thenReturn(List.of("기기-토큰"));
        when(repository.claim(anyString(), anyLong(), any(), any(), anyString(), anyLong(), anyString(), any())).thenReturn(true);
        new DailyNotificationService(repository, (to, subject, text) -> {}, push,
                new UnsubscribeTokens(new AccessTokens(props)), props).run(NINE);
        return push;
    }

    @Test
    void aPushAboutOneContestOpensThatContest() {
        RecordingPush push = runWithPush(List.of(tomorrow(1, "a@example.org")));

        assertThat(push.links).containsExactly("/contests/10?utm_source=notify&utm_medium=push"); // 브리프 10절: 알림을 누르면 해당 공모전 상세로
    }

    @Test
    void aPushAboutSeveralItemsOpensTheCalendar() {
        Candidate other = new Candidate(1, "a@example.org", NotificationSettings.DEFAULT, "CONTEST", 11, "다른 공모전",
                LocalDate.parse("2026-12-14"), null);

        RecordingPush push = runWithPush(List.of(tomorrow(1, "a@example.org"), other));

        assertThat(push.links).containsExactly("/me/calendar?utm_source=notify&utm_medium=push"); // 한 화면으로 정할 수 없으면 내 달력
    }
}
