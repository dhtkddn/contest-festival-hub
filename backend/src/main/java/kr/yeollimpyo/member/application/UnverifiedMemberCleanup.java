package kr.yeollimpyo.member.application;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import kr.yeollimpyo.member.infra.MemberRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 이메일 인증을 마치지 않은 가입 정보를 7일 뒤에 지운다(개인정보 처리방침 3번).
 * 인증 링크는 24시간 뒤 못 쓰게 되고, 지워진 뒤에는 같은 주소로 다시 가입할 수 있다.
 * 메일을 다시 받아 아직 쓸 수 있는 링크가 있으면 그 링크가 끝날 때까지 미룬다.
 * 남의 주소로 가입을 시도한 경우 그 주소가 기한 없이 남는 것을 막는다.
 */
@Service
public class UnverifiedMemberCleanup {

    static final Duration KEEP = Duration.ofDays(7);

    private static final Logger log = LoggerFactory.getLogger(UnverifiedMemberCleanup.class);

    private final MemberRepository members;
    private final Clock clock;

    public UnverifiedMemberCleanup(MemberRepository members, Clock clock) {
        this.members = members;
        this.clock = clock;
    }

    /** @return 지운 회원 수 */
    public int run() {
        LocalDateTime now = LocalDateTime.now(clock);
        int deleted = members.deleteUnverifiedCreatedBefore(now.minus(KEEP), now);
        log.info("인증하지 않은 가입 정보 정리: {}건", deleted); // 주소는 남기지 않는다
        return deleted;
    }
}
