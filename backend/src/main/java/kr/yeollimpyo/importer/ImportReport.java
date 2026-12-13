package kr.yeollimpyo.importer;

import java.util.List;

public record ImportReport(
        int categoriesInserted,
        int contestsInserted,
        int contestsSkipped,
        int schedulesInserted,
        int festivalsInserted,
        int festivalsSkipped,
        List<String> warnings) {

    public String summary() {
        StringBuilder sb = new StringBuilder()
                .append("분야 추가 ").append(categoriesInserted)
                .append(", 공모전 추가 ").append(contestsInserted).append(" (이미 있음 ").append(contestsSkipped).append(")")
                .append(", 일정 추가 ").append(schedulesInserted)
                .append(", 축제 추가 ").append(festivalsInserted).append(" (이미 있음 ").append(festivalsSkipped).append(")")
                .append(", 경고 ").append(warnings.size());
        warnings.forEach(w -> sb.append(System.lineSeparator()).append("  - ").append(w));
        return sb.toString();
    }
}
