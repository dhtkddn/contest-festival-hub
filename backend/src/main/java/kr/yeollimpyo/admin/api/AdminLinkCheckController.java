package kr.yeollimpyo.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import kr.yeollimpyo.linkcheck.LinkCheckRepository;
import kr.yeollimpyo.linkcheck.LinkCheckRepository.DeadLink;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "관리자")
@RestController
@RequestMapping("/api/v1/admin/link-checks")
public class AdminLinkCheckController {

    private final LinkCheckRepository repository;
    private final Clock clock;

    public AdminLinkCheckController(LinkCheckRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Operation(summary = "죽은 링크 목록",
            description = "마지막 점검에서 실패한 링크. failCount는 연속 실패 횟수, lastStatus 0은 연결 자체를 못 했거나 막은 주소.")
    @GetMapping
    public List<DeadLink> dead() {
        return repository.dead(LocalDate.now(clock));
    }
}
