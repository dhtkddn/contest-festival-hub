package kr.yeollimpyo.bookmark.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import kr.yeollimpyo.bookmark.application.BookmarkService;
import kr.yeollimpyo.bookmark.application.BookmarkService.BookmarkIds;
import kr.yeollimpyo.bookmark.application.BookmarkService.ContestBookmarks;
import kr.yeollimpyo.bookmark.application.BookmarkService.FestivalBookmarks;
import kr.yeollimpyo.bookmark.application.BookmarkService.MyCalendar;
import kr.yeollimpyo.bookmark.infra.BookmarkRepository.TargetType;
import kr.yeollimpyo.common.error.BadRequestException;
import kr.yeollimpyo.common.security.CurrentMember;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 찜과 내 달력. 주소에 회원 번호가 없다: 대상은 언제나 토큰의 주인이다. */
@Tag(name = "찜과 내 달력")
@RestController
@RequestMapping("/api/v1/me")
public class BookmarkController {

    private final BookmarkService service;

    public BookmarkController(BookmarkService service) {
        this.service = service;
    }

    @Operation(summary = "찜한 번호 전부", description = "목록·상세 화면에서 찜 표시를 켜는 데 쓴다.")
    @GetMapping("/bookmarks/ids")
    public BookmarkIds ids(@AuthenticationPrincipal Jwt jwt) {
        return service.ids(CurrentMember.id(jwt));
    }

    @Operation(summary = "찜한 공모전", description = "최근에 찜한 순. 마감된 것도 나온다.")
    @GetMapping("/bookmarks/contests")
    public ContestBookmarks contests(@AuthenticationPrincipal Jwt jwt) {
        return service.contests(CurrentMember.id(jwt));
    }

    @Operation(summary = "찜한 축제", description = "최근에 찜한 순. 끝난 것도 나온다.")
    @GetMapping("/bookmarks/festivals")
    public FestivalBookmarks festivals(@AuthenticationPrincipal Jwt jwt) {
        return service.festivals(CurrentMember.id(jwt));
    }

    @Operation(summary = "찜하기", description = "이미 찜했어도 성공한다.")
    @PutMapping("/bookmarks/{type}/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void add(@AuthenticationPrincipal Jwt jwt,
                    @Parameter(description = "contests 또는 festivals") @PathVariable String type, @PathVariable long id) {
        service.add(CurrentMember.id(jwt), targetType(type), id);
    }

    @Operation(summary = "찜 풀기", description = "찜하지 않았어도 성공한다.")
    @DeleteMapping("/bookmarks/{type}/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal Jwt jwt,
                       @Parameter(description = "contests 또는 festivals") @PathVariable String type, @PathVariable long id) {
        service.remove(CurrentMember.id(jwt), targetType(type), id);
    }

    @Operation(summary = "내 달력", description = "찜한 공모전의 접수 마감과 일정, 찜한 축제 기간 중 그 달에 걸친 것.")
    @GetMapping("/calendar")
    public MyCalendar calendar(@AuthenticationPrincipal Jwt jwt,
                               @Parameter(description = "2027-01 꼴") @RequestParam String month) {
        try {
            return service.calendar(CurrentMember.id(jwt), YearMonth.parse(month));
        } catch (DateTimeParseException e) {
            throw new BadRequestException("month는 2027-01 꼴입니다.");
        }
    }

    private static TargetType targetType(String type) {
        return switch (type) {
            case "contests" -> TargetType.CONTEST;
            case "festivals" -> TargetType.FESTIVAL;
            default -> throw new BadRequestException("type은 contests 또는 festivals입니다.");
        };
    }
}
