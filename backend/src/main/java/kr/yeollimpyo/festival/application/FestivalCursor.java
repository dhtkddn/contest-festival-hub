package kr.yeollimpyo.festival.application;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Base64;
import kr.yeollimpyo.common.error.BadRequestException;
import org.jspecify.annotations.Nullable;

/** 축제 목록 커서(ADR-0003): 마지막 항목의 시작일과 id. */
public record FestivalCursor(LocalDate startDate, long id) {

    public String encode() {
        String raw = startDate + "|" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    /** null·빈 문자열이면 첫 쪽(null). 형식이 틀리면 400. */
    public static @Nullable FestivalCursor decode(@Nullable String value) {
        if (value == null || value.isBlank()) return null;
        try {
            String[] p = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8).split("\\|", -1);
            if (p.length != 2) throw new IllegalArgumentException("parts");
            return new FestivalCursor(LocalDate.parse(p[0]), Long.parseLong(p[1]));
        } catch (RuntimeException e) {
            throw new BadRequestException("cursor 형식이 올바르지 않습니다.");
        }
    }
}
