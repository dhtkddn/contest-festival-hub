package kr.yeollimpyo.common.web;

import java.net.URI;
import java.net.URISyntaxException;
import org.jspecify.annotations.Nullable;

/** 화면에서 링크로 쓰이는 주소의 규칙: http·https이고 호스트가 있어야 한다(javascript: 같은 주소 차단). */
public final class WebUrls {

    private WebUrls() {}

    /** @return 문제가 없으면 null, 있으면 사용자에게 보여 줄 이유 */
    public static @Nullable String problem(@Nullable String url) {
        if (url == null || url.isBlank()) return null;
        try {
            URI uri = new URI(url.strip());
            String scheme = uri.getScheme();
            if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                    || uri.getHost() == null) {
                return "주소는 http:// 또는 https://로 시작해야 해요: " + url;
            }
            return null;
        } catch (URISyntaxException e) {
            return "주소 형식이 올바르지 않아요: " + url;
        }
    }
}
