package kr.yeollimpyo.contest.application;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Base64;
import kr.yeollimpyo.common.error.BadRequestException;

/**
 * 목록 커서(ADR-0003). 마지막 항목의 정렬 키와 id를 담는다. 정렬마다 키가 다르므로 정렬 이름도 함께 담아
 * 다른 정렬의 커서를 섞어 쓰면 400으로 거절한다. 사용자가 읽을 값이 아니므로 base64url로 감싼다.
 *
 * <ul>
 *   <li>DEADLINE: 마감일, 마감 시각(없으면 {@link #END_OF_DAY}), id</li>
 *   <li>CLOSED: DEADLINE과 같은 키, 순서만 거꾸로</li>
 *   <li>LATEST: 등록 시각, id</li>
 *   <li>PRIZE: 상금(모르면 null), id</li>
 * </ul>
 */
public record ContestCursor(ContestSort sort, LocalDate endDate, LocalTime endTime,
                            LocalDateTime createdAt, Long prize, long id) {

    /** 마감 시각이 없는 공모전의 정렬용 시각. 같은 날 마감 시각이 있는 것보다 뒤에 온다. */
    public static final LocalTime END_OF_DAY = LocalTime.of(23, 59, 59);

    private static final String NONE = "-";

    public static ContestCursor deadline(LocalDate endDate, LocalTime endTime, long id) {
        return new ContestCursor(ContestSort.DEADLINE, endDate, endTime == null ? END_OF_DAY : endTime, null, null, id);
    }

    public static ContestCursor closed(LocalDate endDate, LocalTime endTime, long id) {
        return new ContestCursor(ContestSort.CLOSED, endDate, endTime == null ? END_OF_DAY : endTime, null, null, id);
    }

    public static ContestCursor latest(LocalDateTime createdAt, long id) {
        return new ContestCursor(ContestSort.LATEST, null, null, createdAt, null, id);
    }

    public static ContestCursor prize(Long prize, long id) {
        return new ContestCursor(ContestSort.PRIZE, null, null, null, prize, id);
    }

    public String encode() {
        String raw = switch (sort) {
            case DEADLINE, CLOSED -> String.join("|", sort.name(), endDate.toString(), endTime.toString(), Long.toString(id));
            case LATEST -> String.join("|", sort.name(), createdAt.toString(), Long.toString(id));
            case PRIZE -> String.join("|", sort.name(), prize == null ? NONE : prize.toString(), Long.toString(id));
        };
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    /** null·빈 문자열이면 첫 쪽(null). 형식이 틀리거나 정렬이 다르면 400. */
    public static ContestCursor decode(String value, ContestSort expected) {
        if (value == null || value.isBlank()) return null;
        try {
            String[] p = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8).split("\\|", -1);
            ContestSort sort = ContestSort.valueOf(p[0]);
            if (sort != expected) throw new BadRequestException("다른 정렬의 cursor입니다. 첫 쪽부터 다시 불러오세요.");
            return switch (sort) {
                case DEADLINE, CLOSED -> {
                    expectParts(p, 4);
                    yield new ContestCursor(sort, LocalDate.parse(p[1]), LocalTime.parse(p[2]), null, null, Long.parseLong(p[3]));
                }
                case LATEST -> {
                    expectParts(p, 3);
                    yield new ContestCursor(sort, null, null, LocalDateTime.parse(p[1]), null, Long.parseLong(p[2]));
                }
                case PRIZE -> {
                    expectParts(p, 3);
                    yield new ContestCursor(sort, null, null, null, NONE.equals(p[1]) ? null : Long.valueOf(p[1]), Long.parseLong(p[2]));
                }
            };
        } catch (BadRequestException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new BadRequestException("cursor 형식이 올바르지 않습니다.");
        }
    }

    private static void expectParts(String[] parts, int n) {
        if (parts.length != n) throw new IllegalArgumentException("parts");
    }
}
