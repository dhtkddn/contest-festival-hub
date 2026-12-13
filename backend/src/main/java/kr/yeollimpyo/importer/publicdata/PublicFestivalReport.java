package kr.yeollimpyo.importer.publicdata;

import java.util.List;

/** 공공데이터 축제 가져오기 결과. skipped는 주소나 시작일이 없어 넣지 못한 행. */
public record PublicFestivalReport(int inserted, int updated, int skipped, List<String> warnings) {

    public String summary() {
        StringBuilder sb = new StringBuilder()
                .append("축제 추가 ").append(inserted)
                .append(", 갱신 ").append(updated)
                .append(", 건너뜀 ").append(skipped)
                .append(", 경고 ").append(warnings.size());
        warnings.forEach(w -> sb.append(System.lineSeparator()).append("  - ").append(w));
        return sb.toString();
    }
}
