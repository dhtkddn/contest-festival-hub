package kr.yeollimpyo.notification.application;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import kr.yeollimpyo.common.config.AppProperties;
import kr.yeollimpyo.common.mail.MailPort;
import kr.yeollimpyo.common.push.PushPort;
import kr.yeollimpyo.notification.domain.Trigger;
import kr.yeollimpyo.notification.infra.NotificationRepository;
import kr.yeollimpyo.notification.infra.NotificationRepository.Candidate;
import kr.yeollimpyo.notification.infra.NotificationRepository.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 하루 한 번 도는 찜 알림(ADR-0021).
 *
 * <ul>
 *   <li>밤 9시~아침 8시에는 한 건도 보내지 않는다. 스케줄이 9시여도 여기서 다시 확인한다.</li>
 *   <li>보내기 전에 발송 기록부터 넣고, 넣는 데 성공한 건만 보낸다(같은 알림 두 번 방지).</li>
 *   <li>한 회원의 여러 건은 수단마다 한 통으로 묶는다.</li>
 * </ul>
 */
@Service
public class DailyNotificationService {

    /** 이 시각부터 보낼 수 있다. */
    public static final LocalTime QUIET_END = LocalTime.of(8, 0);
    /** 이 시각부터는 보내지 않는다. */
    public static final LocalTime QUIET_START = LocalTime.of(21, 0);

    /** @param quietHours 조용한 시간이라 아무것도 하지 않았는지 */
    public record Result(boolean quietHours, int mails, int pushes, int items) {}

    record Item(Candidate candidate, Trigger trigger) {
        String key(Channel channel) {
            return candidate.memberId() + "|" + channel + "|" + candidate.targetType() + "|" + candidate.targetId()
                    + "|" + trigger + "|" + candidate.baseDate();
        }
    }

    private static final Logger log = LoggerFactory.getLogger(DailyNotificationService.class);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("M.d");
    private static final String[] WEEKDAYS = {"월", "화", "수", "목", "금", "토", "일"};

    private final NotificationRepository repository;
    private final MailPort mail;
    private final PushPort push;
    private final UnsubscribeTokens unsubscribeTokens;
    private final AppProperties props;

    public DailyNotificationService(NotificationRepository repository, MailPort mail, PushPort push,
                                    UnsubscribeTokens unsubscribeTokens, AppProperties props) {
        this.repository = repository;
        this.mail = mail;
        this.push = push;
        this.unsubscribeTokens = unsubscribeTokens;
        this.props = props;
    }

    /** @param now 한국 시각 */
    public Result run(LocalDateTime now) {
        LocalTime time = now.toLocalTime();
        if (time.isBefore(QUIET_END) || !time.isBefore(QUIET_START)) {
            log.warn("조용한 시간({})이라 알림을 보내지 않습니다.", time);
            return new Result(true, 0, 0, 0);
        }
        LocalDate today = now.toLocalDate();
        Map<Long, List<Item>> byMember = new LinkedHashMap<>();
        for (Item item : items(today, time)) {
            byMember.computeIfAbsent(item.candidate().memberId(), k -> new ArrayList<>()).add(item);
        }

        int mails = 0;
        int pushes = 0;
        int count = 0;
        for (List<Item> items : byMember.values()) {
            try {
                int mailed = sendMail(items, now);
                if (mailed > 0) {
                    mails++;
                    count += mailed;
                }
                if (sendPush(items, now)) {
                    pushes++;
                }
            } catch (RuntimeException e) {
                // 한 회원에서 DB 오류가 나도 나머지 회원의 알림은 계속 보낸다
                log.error("회원 한 명의 알림을 처리하지 못했습니다 ({})", e.getClass().getSimpleName());
            }
        }
        log.info("찜 알림: 메일 {}통, 푸시 {}건, 항목 {}건", mails, pushes, count);
        return new Result(false, mails, pushes, count);
    }

    /** 오늘 알릴 것. 회원이 끈 시점과 이미 접수가 끝난 당일 마감은 뺀다. */
    private List<Item> items(LocalDate today, LocalTime time) {
        Map<LocalDate, Trigger> contestTriggers = new LinkedHashMap<>();
        for (Trigger t : List.of(Trigger.D0, Trigger.D1, Trigger.D3, Trigger.D7)) {
            contestTriggers.put(today.plusDays(t.daysBefore()), t);
        }
        List<Item> items = new ArrayList<>();
        for (Candidate c : repository.contestCandidates(contestTriggers.keySet())) {
            Trigger trigger = contestTriggers.get(c.baseDate());
            if (trigger == Trigger.D0 && c.endTime() != null && !c.endTime().isAfter(time)) continue;
            if (c.settings().wants(trigger)) items.add(new Item(c, trigger));
        }
        for (Candidate c : repository.festivalCandidates(today.plusDays(Trigger.FESTIVAL_EVE.daysBefore()))) {
            if (c.settings().wants(Trigger.FESTIVAL_EVE)) items.add(new Item(c, Trigger.FESTIVAL_EVE));
        }
        return items;
    }

    private List<Item> claim(List<Item> items, Channel channel, LocalDateTime now) {
        return items.stream().filter(i -> repository.claim(i.key(channel), i.candidate().memberId(), now.toLocalDate(),
                channel, i.candidate().targetType(), i.candidate().targetId(), i.trigger().name(), now)).toList();
    }

    /** @return 메일 한 통에 담겨 나간 항목 수. 안 나갔으면 0 */
    private int sendMail(List<Item> items, LocalDateTime now) {
        Candidate member = items.getFirst().candidate();
        if (!member.settings().emailEnabled()) return 0;
        List<Item> claimed = claim(items, Channel.EMAIL, now);
        if (claimed.isEmpty()) return 0;
        boolean sent = deliver(claimed, Channel.EMAIL,
                () -> mail.send(member.email(), subject(claimed), mailText(member.memberId(), claimed)));
        return sent ? claimed.size() : 0;
    }

    private boolean sendPush(List<Item> items, LocalDateTime now) {
        Candidate member = items.getFirst().candidate();
        if (!member.settings().pushEnabled() || !push.configured()) return false;
        List<String> tokens = repository.deviceTokens(member.memberId());
        if (tokens.isEmpty()) return false;
        List<Item> claimed = claim(items, Channel.PUSH, now);
        if (claimed.isEmpty()) return false;
        List<String> dead = new ArrayList<>();
        boolean sent = deliver(claimed, Channel.PUSH,
                () -> dead.addAll(push.send(tokens, "찜한 일정 알림", pushBody(claimed), pushPath(claimed))));
        if (sent) repository.deleteDeviceTokens(dead);
        return sent;
    }

    /** 알림을 눌렀을 때 열 화면. 한 건에 대한 알림이면 그 상세, 여러 건이면 내 달력(브리프 10절). */
    static String pushPath(List<Item> items) {
        List<String> paths = items.stream().map(i -> switch (i.candidate().targetType()) {
            case "CONTEST" -> "/contests/" + i.candidate().targetId();
            case "FESTIVAL" -> "/festivals/" + i.candidate().targetId();
            default -> "/me/calendar";
        }).distinct().toList();
        return (paths.size() == 1 ? paths.getFirst() : "/me/calendar") + "?utm_source=notify&utm_medium=push";
    }

    /**
     * 보내고 결과를 기록한다. "보내기 실패"만 FAILED로 적는다.
     * 보낸 뒤 기록에 실패한 건은 PENDING으로 남겨 다시 보내지 않는다(FAILED로 적으면 다음 실행이 또 보낸다).
     */
    private boolean deliver(List<Item> claimed, Channel channel, Runnable send) {
        List<String> keys = claimed.stream().map(i -> i.key(channel)).toList();
        try {
            send.run();
        } catch (RuntimeException e) {
            log.warn("알림을 보내지 못했습니다: {} {}건 ({})", channel, keys.size(), e.getClass().getSimpleName());
            repository.mark(keys, false);
            return false;
        }
        try {
            repository.mark(keys, true);
        } catch (RuntimeException e) {
            log.error("알림은 보냈지만 기록하지 못했습니다: {} {}건 ({})", channel, keys.size(), e.getClass().getSimpleName());
        }
        return true;
    }

    private String subject(List<Item> items) {
        return "[" + props.name() + "] 찜한 일정 알림 " + items.size() + "건";
    }

    private String mailText(long memberId, List<Item> items) {
        StringBuilder sb = new StringBuilder("찜해 둔 일정을 알려 드려요.\n");
        appendSection(sb, "공모전 접수 마감", items, "CONTEST", "/contests/");
        appendSection(sb, "축제", items, "FESTIVAL", "/festivals/");
        sb.append("\n알림 시점은 내 정보에서 바꿀 수 있어요.\n").append(props.webBaseUrl()).append("/me\n");
        sb.append("\n이메일 알림을 그만 받으려면 아래 주소를 눌러 주세요.\n").append(props.webBaseUrl())
                .append("/unsubscribe?token=").append(unsubscribeTokens.issue(memberId)).append('\n');
        return sb.toString();
    }

    private void appendSection(StringBuilder sb, String heading, List<Item> items, String targetType, String path) {
        List<Item> section = items.stream().filter(i -> i.candidate().targetType().equals(targetType)).toList();
        if (section.isEmpty()) return;
        sb.append('\n').append(heading).append('\n');
        for (Item item : section) {
            sb.append("- ").append(line(item)).append("\n  ").append(props.webBaseUrl()).append(path)
                    .append(item.candidate().targetId()).append("?utm_source=notify&utm_medium=email").append('\n');
        }
    }

    private static String pushBody(List<Item> items) {
        String first = line(items.getFirst());
        return items.size() == 1 ? first : first + " 외 " + (items.size() - 1) + "건";
    }

    static String line(Item item) {
        Candidate c = item.candidate();
        String when = switch (item.trigger()) {
            case D0 -> "오늘 마감" + (c.endTime() == null ? "" : "(" + c.endTime().format(DateTimeFormatter.ofPattern("HH:mm")) + "까지)");
            case D1 -> "내일 마감";
            case D3, D7 -> item.trigger().daysBefore() + "일 뒤 마감";
            case FESTIVAL_EVE -> "내일 시작";
        };
        DayOfWeek day = c.baseDate().getDayOfWeek();
        return when + " " + c.baseDate().format(DAY) + "(" + WEEKDAYS[day.getValue() - 1] + "): " + c.title();
    }
}
