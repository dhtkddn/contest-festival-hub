package kr.yeollimpyo.linkcheck;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import kr.yeollimpyo.linkcheck.LinkCheckRepository.Target;
import kr.yeollimpyo.linkcheck.SafeLinkProbe.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 링크가 살아 있는지 하루 한 번 확인한다. 고치는 것은 사람(관리자)이 한다. 자동으로 숨기지 않는다.
 * 한 번의 실패로 죽었다고 단정하지 않도록 연속 실패 횟수를 쌓아 보여 준다.
 */
@Service
public class LinkCheckService {

    private static final Logger log = LoggerFactory.getLogger(LinkCheckService.class);

    public record Summary(int checked, int failed) {}

    private final LinkCheckRepository repository;
    private final SafeLinkProbe probe;
    private final Clock clock;

    public LinkCheckService(LinkCheckRepository repository, SafeLinkProbe probe, Clock clock) {
        this.repository = repository;
        this.probe = probe;
        this.clock = clock;
    }

    public Summary run() {
        int checked = 0;
        int failed = 0;
        for (Target target : repository.targets(LocalDate.now(clock))) {
            Result result;
            try {
                result = probe.check(target.url());
            } catch (RuntimeException e) {
                // 한 링크 때문에 나머지 점검이 멈추면 안 된다. 주소는 로그에 남기지 않고 번호만 남긴다.
                log.warn("링크 점검 중 예외: {} {} ({})", target.type(), target.linkId(), e.getClass().getSimpleName());
                result = new Result(SafeLinkProbe.Outcome.UNREACHABLE, 0);
            }
            repository.record(target, result.alive(), result.status(), LocalDateTime.now(clock));
            checked++;
            if (!result.alive()) {
                failed++;
            }
        }
        log.info("링크 점검: {}건 확인, {}건 실패", checked, failed);
        return new Summary(checked, failed);
    }
}
