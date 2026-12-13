package kr.yeollimpyo.importer.sheet;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 시트 칸 값 변환 규칙. 빈칸과 "미확인"은 모른다는 뜻이라 null로 바꾼다(브리프 5.1절).
 * 형식이 틀린 값은 짐작하지 않고 예외를 던진다.
 */
public final class SheetValues {

    private static final String UNKNOWN = "미확인";
    private static final Pattern LEADING_TIME = Pattern.compile("^(\\d{1,2}):(\\d{2})");

    private SheetValues() {}

    public static String text(String raw) {
        if (raw == null) return null;
        String v = raw.strip();
        return v.isEmpty() || v.equals(UNKNOWN) ? null : v;
    }

    public static LocalDate date(String raw) {
        String v = text(raw);
        if (v == null) return null;
        try {
            return LocalDate.parse(v);
        } catch (DateTimeParseException e) {
            throw new SheetFormatException("날짜 형식이 아닙니다(YYYY-MM-DD): " + v);
        }
    }

    /** "18:00", "18:00 마감"처럼 앞에 오는 시각만 읽는다. */
    public static LocalTime time(String raw) {
        String v = text(raw);
        if (v == null) return null;
        Matcher m = LEADING_TIME.matcher(v);
        if (!m.find()) throw new SheetFormatException("시각 형식이 아닙니다(HH:MM): " + v);
        return LocalTime.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
    }

    public static Integer integer(String raw) {
        String v = text(raw);
        if (v == null) return null;
        try {
            return Integer.valueOf(v.replace(",", ""));
        } catch (NumberFormatException e) {
            throw new SheetFormatException("숫자가 아닙니다: " + v);
        }
    }

    public static boolean flag(String raw) {
        return "O".equalsIgnoreCase(text(raw));
    }
}
