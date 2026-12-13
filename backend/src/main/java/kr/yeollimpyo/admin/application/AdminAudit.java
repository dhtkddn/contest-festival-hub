package kr.yeollimpyo.admin.application;

import java.time.Clock;
import java.time.LocalDateTime;
import kr.yeollimpyo.admin.infra.AdminRepository;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/** 관리자가 바꾼 것을 남긴다(브리프 11절). 바꾼 뒤의 값을 JSON으로 적는다. */
@Component
public class AdminAudit {

    private final AdminRepository repository;
    private final ObjectMapper json;
    private final Clock clock;

    public AdminAudit(AdminRepository repository, ObjectMapper json, Clock clock) {
        this.repository = repository;
        this.json = json;
        this.clock = clock;
    }

    public void record(long adminId, String action, String targetType, @Nullable Long targetId, @Nullable Object after) {
        repository.audit(adminId, action, targetType, targetId, after == null ? null : json.writeValueAsString(after),
                LocalDateTime.now(clock));
    }
}
