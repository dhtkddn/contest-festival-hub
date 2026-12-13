package kr.yeollimpyo.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import kr.yeollimpyo.admin.infra.AdminRepository;
import kr.yeollimpyo.admin.infra.AdminRepository.AuditRow;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "관리자")
@RestController
@RequestMapping("/api/v1/admin/audit-logs")
public class AdminAuditController {

    private final AdminRepository repository;

    public AdminAuditController(AdminRepository repository) {
        this.repository = repository;
    }

    @Operation(summary = "관리자 작업 기록", description = "최근 200건.")
    @GetMapping
    public List<AuditRow> recent() {
        return repository.recentAudit(200);
    }
}
