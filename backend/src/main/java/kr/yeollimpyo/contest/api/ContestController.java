package kr.yeollimpyo.contest.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import kr.yeollimpyo.common.error.BadRequestException;
import kr.yeollimpyo.contest.application.ContestCursor;
import kr.yeollimpyo.contest.application.ContestQueryService;
import kr.yeollimpyo.contest.application.ContestSearch;
import kr.yeollimpyo.contest.application.ContestSort;
import kr.yeollimpyo.contest.application.ContestViews.CategoryNode;
import kr.yeollimpyo.contest.application.ContestViews.ContestDetail;
import kr.yeollimpyo.contest.application.ContestViews.ContestPage;
import kr.yeollimpyo.contest.domain.ContestStatus;
import kr.yeollimpyo.contest.domain.HostType;
import kr.yeollimpyo.contest.domain.ParticipationType;
import kr.yeollimpyo.contest.domain.ProgressMode;
import kr.yeollimpyo.contest.domain.SchoolLevel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "공모전")
@RestController
@RequestMapping("/api/v1")
public class ContestController {

    private final ContestQueryService service;

    public ContestController(ContestQueryService service) {
        this.service = service;
    }

    @Operation(summary = "공모전 목록", description = "기본은 접수 중 + 접수 예정, 마감 임박순. 필터 값을 여러 개 주면 그중 하나라도 맞는 것.")
    @GetMapping("/contests")
    public ContestPage list(
            @RequestParam(required = false) List<SchoolLevel> level,
            @Parameter(description = "분야 id. 대분류면 소분류 포함") @RequestParam(required = false) List<Long> category,
            @RequestParam(required = false) List<ParticipationType> participation,
            @RequestParam(required = false) List<ProgressMode> mode,
            @RequestParam(required = false) List<HostType> hostType,
            @RequestParam(defaultValue = "false") boolean noRegionLimit,
            @RequestParam(required = false) Integer age,
            @Parameter(description = "공모전명·주최 기관 검색") @RequestParam(required = false) String q,
            @Parameter(description = "open, upcoming") @RequestParam(required = false) List<String> status,
            @Parameter(description = "deadline(기본), latest, prize") @RequestParam(required = false) String sort,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "" + ContestQueryService.DEFAULT_SIZE) int size) {
        if (size < 1 || size > ContestQueryService.MAX_SIZE) {
            throw new BadRequestException("size는 1부터 " + ContestQueryService.MAX_SIZE + "까지입니다.");
        }
        if (age != null && (age < 0 || age > 150)) {
            throw new BadRequestException("age는 0부터 150까지입니다.");
        }
        ContestSort contestSort = ContestSort.parse(sort);
        ContestSearch search = new ContestSearch(level, category, participation, mode, hostType,
                noRegionLimit, age, q, statuses(status));
        return service.list(search, contestSort, ContestCursor.decode(cursor, contestSort), size);
    }

    @Operation(summary = "공모전 상세", description = "마감된 공모전도 볼 수 있다. 숨긴 공모전은 404.")
    @GetMapping("/contests/{id}")
    public ContestDetail detail(@PathVariable long id) {
        return service.detail(id);
    }

    @Operation(summary = "분야 트리")
    @GetMapping("/categories")
    public List<CategoryNode> categories() {
        return service.categoryTree();
    }

    private static Set<ContestStatus> statuses(List<String> values) {
        if (values == null || values.isEmpty()) return Set.of();
        Set<ContestStatus> out = EnumSet.noneOf(ContestStatus.class);
        for (String v : values) {
            out.add(Arrays.stream(new ContestStatus[] {ContestStatus.OPEN, ContestStatus.UPCOMING})
                    .filter(s -> s.name().equalsIgnoreCase(v))
                    .findFirst()
                    .orElseThrow(() -> new BadRequestException("status는 open, upcoming 중에서 고릅니다.")));
        }
        return out;
    }
}
