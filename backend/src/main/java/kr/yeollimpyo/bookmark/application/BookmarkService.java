package kr.yeollimpyo.bookmark.application;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import kr.yeollimpyo.bookmark.infra.BookmarkRepository;
import kr.yeollimpyo.bookmark.infra.BookmarkRepository.CalendarRow;
import kr.yeollimpyo.bookmark.infra.BookmarkRepository.TargetType;
import kr.yeollimpyo.common.error.BadRequestException;
import kr.yeollimpyo.common.error.NotFoundException;
import kr.yeollimpyo.contest.application.ContestQueryService;
import kr.yeollimpyo.contest.application.ContestViews.ContestSummary;
import kr.yeollimpyo.festival.application.FestivalQueryService;
import kr.yeollimpyo.festival.application.FestivalViews.FestivalSummary;
import org.springframework.stereotype.Service;

/**
 * 찜과 내 달력. 찜 표에는 외래 키가 없어서(종류가 둘) 대상이 있는지를 여기서 확인한다.
 * 숨겨진 대상은 새로 찜할 수 없고 목록·달력에서도 빠진다. 찜 해제는 대상이 없어졌어도 된다.
 */
@Service
public class BookmarkService {

    static final int MAX_BOOKMARKS = 300;

    public record BookmarkIds(List<Long> contestIds, List<Long> festivalIds) {}

    public record ContestBookmarks(List<ContestSummary> items) {}

    public record FestivalBookmarks(List<FestivalSummary> items) {}

    public record MyCalendar(String month, List<CalendarRow> items) {}

    private final BookmarkRepository bookmarks;
    private final ContestQueryService contests;
    private final FestivalQueryService festivals;
    private final Clock clock;

    public BookmarkService(BookmarkRepository bookmarks, ContestQueryService contests,
                           FestivalQueryService festivals, Clock clock) {
        this.bookmarks = bookmarks;
        this.contests = contests;
        this.festivals = festivals;
        this.clock = clock;
    }

    public void add(long memberId, TargetType type, long targetId) {
        boolean visible = type == TargetType.CONTEST ? contests.existsVisible(targetId) : festivals.existsVisible(targetId);
        if (!visible) {
            throw new NotFoundException(type == TargetType.CONTEST ? "공모전을 찾을 수 없습니다." : "축제를 찾을 수 없습니다.");
        }
        if (!bookmarks.exists(memberId, type, targetId) && bookmarks.count(memberId) >= MAX_BOOKMARKS) {
            throw new BadRequestException("찜은 %d개까지 할 수 있어요. 지난 찜을 정리해 주세요.".formatted(MAX_BOOKMARKS));
        }
        bookmarks.add(memberId, type, targetId, LocalDateTime.now(clock));
    }

    public void remove(long memberId, TargetType type, long targetId) {
        bookmarks.remove(memberId, type, targetId);
    }

    public BookmarkIds ids(long memberId) {
        return new BookmarkIds(bookmarks.targetIds(memberId, TargetType.CONTEST),
                bookmarks.targetIds(memberId, TargetType.FESTIVAL));
    }

    public ContestBookmarks contests(long memberId) {
        return new ContestBookmarks(contests.summariesByIds(bookmarks.targetIds(memberId, TargetType.CONTEST)));
    }

    public FestivalBookmarks festivals(long memberId) {
        return new FestivalBookmarks(festivals.summariesByIds(bookmarks.targetIds(memberId, TargetType.FESTIVAL)));
    }

    /** 그 달에 걸친 찜한 일정: 공모전 접수 마감, 공모전의 다른 일정, 축제 기간. 시작일 순. */
    public MyCalendar calendar(long memberId, YearMonth month) {
        var from = month.atDay(1);
        var to = month.atEndOfMonth();
        List<CalendarRow> rows = new ArrayList<>(bookmarks.contestDeadlines(memberId, from, to));
        rows.addAll(bookmarks.contestSchedules(memberId, from, to));
        rows.addAll(bookmarks.festivals(memberId, from, to));
        rows.sort(Comparator.comparing(CalendarRow::startDate).thenComparing(CalendarRow::type)
                .thenComparing(CalendarRow::id).thenComparing(CalendarRow::kind));
        return new MyCalendar(month.toString(), rows);
    }
}
