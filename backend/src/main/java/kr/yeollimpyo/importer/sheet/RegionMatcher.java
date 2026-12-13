package kr.yeollimpyo.importer.sheet;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 시트의 지역 이름(서울, 충북 충주, 부산·경남)을 행정표준코드로 바꾼다(ADR-0009).
 * 모르는 이름은 짐작하지 않고 경고로 남긴다.
 */
public class RegionMatcher {

    private final Map<String, String> sidoByName = new HashMap<>();
    private final Map<String, String> sigunguByParentAndName = new HashMap<>();

    public RegionMatcher(List<RegionRef> regions) {
        for (RegionRef r : regions) {
            if (r.parentCode() == null) {
                put(sidoByName, r.name(), r.code());
                put(sidoByName, r.shortName(), r.code());
                if (r.formerNames() != null) {
                    for (String former : r.formerNames().split(",")) put(sidoByName, former.strip(), r.code());
                }
            } else {
                sigunguByParentAndName.put(r.parentCode() + "|" + r.name(), r.code());
            }
        }
    }

    private static void put(Map<String, String> map, String key, String code) {
        if (key != null && !key.isBlank()) map.put(key, code);
    }

    public Optional<String> sido(String name) {
        return Optional.ofNullable(name == null ? null : sidoByName.get(name.strip()));
    }

    /** "충주"처럼 시·군·구가 빠진 이름도 찾는다. */
    public Optional<String> sigungu(String sidoCode, String name) {
        if (sidoCode == null || name == null) return Optional.empty();
        String n = name.strip();
        for (String candidate : List.of(n, n + "시", n + "군", n + "구")) {
            String code = sigunguByParentAndName.get(sidoCode + "|" + candidate);
            if (code != null) return Optional.of(code);
        }
        return Optional.empty();
    }

    /**
     * 지역 제한 글을 코드 목록으로. "·"는 여러 지역, 공백 뒤는 시군구.
     * 시군구를 아직 모르면 시도 단위로 제한한다(제한을 빼먹는 것보다 넓게 거는 쪽이 안전).
     */
    public RegionMatch restriction(String text) {
        List<String> codes = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        if (text == null || text.isBlank()) return new RegionMatch(codes, warnings);

        for (String part : text.split("·")) {
            String[] tokens = part.strip().split("\\s+", 2);
            Optional<String> sido = sido(tokens[0]);
            if (sido.isEmpty()) {
                warnings.add("지역 제한 '" + part.strip() + "'의 시도를 찾지 못했습니다");
                continue;
            }
            if (tokens.length == 1) {
                codes.add(sido.get());
                continue;
            }
            Optional<String> sigungu = sigungu(sido.get(), tokens[1]);
            if (sigungu.isPresent()) {
                codes.add(sigungu.get());
            } else {
                codes.add(sido.get());
                warnings.add("지역 제한 '" + part.strip() + "'의 시군구 '" + tokens[1]
                        + "'를 찾지 못해 시도 단위로 넣었습니다(시군구 목록은 4단계)");
            }
        }
        return new RegionMatch(codes, warnings);
    }
}
