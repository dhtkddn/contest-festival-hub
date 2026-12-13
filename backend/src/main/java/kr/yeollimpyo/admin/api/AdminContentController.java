package kr.yeollimpyo.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kr.yeollimpyo.admin.application.AdminContentService;
import kr.yeollimpyo.admin.application.AdminContentService.Kind;
import kr.yeollimpyo.admin.application.AdminInputs.ContestInput;
import kr.yeollimpyo.admin.application.AdminInputs.FestivalInput;
import kr.yeollimpyo.admin.infra.AdminContentRepository.Page;
import kr.yeollimpyo.common.security.CurrentAdmin;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "관리자")
@RestController
@RequestMapping("/api/v1/admin")
public class AdminContentController {

    public record Created(long id) {}

    private final AdminContentService service;

    public AdminContentController(AdminContentService service) {
        this.service = service;
    }

    @Operation(summary = "공모전 목록(숨김 포함)", description = "최근 등록순, 50건씩.")
    @GetMapping("/contests")
    public Page contests(@RequestParam @Nullable String q, @RequestParam(defaultValue = "0") int page) {
        return service.contests(q, page);
    }

    @Operation(summary = "공모전 한 건(수정 화면용)")
    @GetMapping("/contests/{id}")
    public ContestInput contest(@PathVariable long id) {
        return service.contest(id);
    }

    @Operation(summary = "공모전 등록")
    @PostMapping("/contests")
    @ResponseStatus(HttpStatus.CREATED)
    public Created createContest(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ContestInput body) {
        return new Created(service.createContest(CurrentAdmin.id(jwt), body));
    }

    @Operation(summary = "공모전 수정", description = "보낸 값으로 전부 바꾼다.")
    @PutMapping("/contests/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateContest(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody ContestInput body) {
        service.updateContest(CurrentAdmin.id(jwt), id, body);
    }

    @Operation(summary = "공모전 숨김")
    @PostMapping("/contests/{id}/hide")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void hideContest(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        service.setHidden(CurrentAdmin.id(jwt), Kind.CONTEST, id, true);
    }

    @Operation(summary = "공모전 숨김 해제")
    @DeleteMapping("/contests/{id}/hide")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unhideContest(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        service.setHidden(CurrentAdmin.id(jwt), Kind.CONTEST, id, false);
    }

    @Operation(summary = "축제 목록(숨김 포함)", description = "최근 등록순, 50건씩.")
    @GetMapping("/festivals")
    public Page festivals(@RequestParam @Nullable String q, @RequestParam(defaultValue = "0") int page) {
        return service.festivals(q, page);
    }

    @Operation(summary = "축제 한 건(수정 화면용)")
    @GetMapping("/festivals/{id}")
    public FestivalInput festival(@PathVariable long id) {
        return service.festival(id);
    }

    @Operation(summary = "축제 등록")
    @PostMapping("/festivals")
    @ResponseStatus(HttpStatus.CREATED)
    public Created createFestival(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody FestivalInput body) {
        return new Created(service.createFestival(CurrentAdmin.id(jwt), body));
    }

    @Operation(summary = "축제 수정", description = "보낸 값으로 전부 바꾼다.")
    @PutMapping("/festivals/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateFestival(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody FestivalInput body) {
        service.updateFestival(CurrentAdmin.id(jwt), id, body);
    }

    @Operation(summary = "축제 숨김")
    @PostMapping("/festivals/{id}/hide")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void hideFestival(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        service.setHidden(CurrentAdmin.id(jwt), Kind.FESTIVAL, id, true);
    }

    @Operation(summary = "축제 숨김 해제")
    @DeleteMapping("/festivals/{id}/hide")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unhideFestival(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        service.setHidden(CurrentAdmin.id(jwt), Kind.FESTIVAL, id, false);
    }
}
