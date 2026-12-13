package kr.yeollimpyo.importer.publicdata;

import static kr.yeollimpyo.importer.sheet.SheetValues.text;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import kr.yeollimpyo.importer.sheet.RegionMatcher;
import org.jspecify.annotations.Nullable;

/**
 * 전국문화축제표준데이터(공공데이터포털) 한 행 → {@link PublicFestivalRow}.
 * 파일에는 지역 코드가 없어 주소 앞부분(시도, 시군구 이름)으로 찾는다(ADR-0009). 옛 이름(전라남도, 강원도)도 받는다.
 * 넣을 수 없는 행(시작일 없음, 시도를 모름)은 이유를 돌려주고 건너뛴다. 값을 짐작해 채우지 않는다.
 */
public class PublicFestivalRowMapper {

    /** 이 열이 없으면 표준 파일이 아니다. */
    public static final List<String> REQUIRED_COLUMNS =
            List.of("축제명", "축제시작일자", "축제종료일자", "소재지도로명주소", "소재지지번주소");

    private static final String SEJONG_SIDO = "36";
    private static final Pattern BARE_HOST = Pattern.compile("^[\\w-]+(\\.[\\w-]+)+(/\\S*)?$");

    /** 변환 결과. row가 null이면 건너뛴 행이고 problem에 이유가 있다. warning은 넣었지만 알릴 것. */
    public record Result(@Nullable PublicFestivalRow row, @Nullable String problem, @Nullable String warning) {}

    private final RegionMatcher regions;

    public PublicFestivalRowMapper(RegionMatcher regions) {
        this.regions = regions;
    }

    public Result map(Map<String, String> raw) {
        String name = text(raw.get("축제명"));
        if (name == null) return skipped("축제명이 빈 행");
        String label = "축제 '" + name + "'";

        LocalDate start;
        LocalDate end;
        try {
            start = date(raw.get("축제시작일자"));
            end = date(raw.get("축제종료일자"));
        } catch (DateTimeParseException e) {
            return skipped(label + ": 날짜 형식이 아닙니다(YYYY-MM-DD)");
        }
        if (start == null) return skipped(label + ": 시작일이 없습니다");
        if (end != null && end.isBefore(start)) return skipped(label + ": 종료일이 시작일보다 앞섭니다");

        String road = text(raw.get("소재지도로명주소"));
        String jibun = text(raw.get("소재지지번주소"));
        String address = road != null ? road : jibun;
        if (address == null) return skipped(label + ": 주소가 없어 지역을 알 수 없습니다");

        String[] tokens = address.split("\\s+");
        Optional<String> sido = regions.sido(tokens[0]);
        if (sido.isEmpty()) return skipped(label + ": 주소의 시도 '" + tokens[0] + "'를 찾지 못했습니다");

        String sigunguName = null;
        String sigunguCode = null;
        String warning = null;
        if (sido.get().equals(SEJONG_SIDO)) {
            // 세종은 시군구가 없는 시도라 주소 둘째 토막이 길 이름이다
            sigunguCode = regions.sigungu(SEJONG_SIDO, "세종시").orElse(null);
        } else if (tokens.length > 1) {
            sigunguName = tokens[1];
            sigunguCode = regions.sigungu(sido.get(), sigunguName).orElse(null);
            if (sigunguCode == null) {
                warning = label + ": 시군구 '" + sigunguName + "'를 찾지 못해 이름만 넣었습니다(행정구역 개편 여부 확인)";
            }
        }

        BigDecimal lat = decimal(raw.get("위도"));
        BigDecimal lng = decimal(raw.get("경도"));
        if (lat == null || lng == null || !inKorea(lat, lng)) {
            lat = null;
            lng = null;
        }

        LocalDate dataDate;
        try {
            dataDate = date(raw.get("데이터기준일자"));
        } catch (DateTimeParseException e) {
            dataDate = null;
        }

        return new Result(new PublicFestivalRow(name, sido.get(), sigunguCode, sigunguCode == null ? sigunguName : null,
                text(raw.get("개최장소")), road, jibun, lat, lng, start, end, text(raw.get("전화번호")),
                organizer(raw), homepage(raw.get("홈페이지주소")), dataDate, key(name, start, address)), null, warning);
    }

    private static Result skipped(String problem) {
        return new Result(null, problem, null);
    }

    private static @Nullable LocalDate date(@Nullable String raw) {
        String v = text(raw);
        return v == null ? null : LocalDate.parse(v);
    }

    private static @Nullable BigDecimal decimal(@Nullable String raw) {
        String v = text(raw);
        if (v == null) return null;
        try {
            return new BigDecimal(v);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 위도·경도가 뒤바뀌었거나 0인 행이 있어, 우리나라 범위를 벗어나면 좌표를 모르는 것으로 둔다. */
    private static boolean inKorea(BigDecimal lat, BigDecimal lng) {
        double la = lat.doubleValue();
        double lo = lng.doubleValue();
        return la >= 33 && la <= 39 && lo >= 124 && lo <= 132;
    }

    private static @Nullable String organizer(Map<String, String> raw) {
        Set<String> names = new LinkedHashSet<>();
        for (String column : List.of("주최기관명", "주관기관명")) {
            String v = text(raw.get(column));
            if (v != null) names.add(v);
        }
        return names.isEmpty() ? null : String.join(", ", names);
    }

    /** 주소에 http가 빠진 값(www.example.org)은 http://를 붙인다. 주소처럼 보이지 않으면 버린다. */
    static @Nullable String homepage(@Nullable String raw) {
        String v = text(raw);
        if (v == null) return null;
        if (v.startsWith("http://") || v.startsWith("https://")) return v;
        return BARE_HOST.matcher(v).matches() ? "http://" + v : null;
    }

    /** 표준 파일에는 고유 번호가 없어 이름, 시작일, 주소로 같은 축제인지 가린다. */
    private static String key(String name, LocalDate start, String address) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest((name + "|" + start + "|" + address).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 20);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
