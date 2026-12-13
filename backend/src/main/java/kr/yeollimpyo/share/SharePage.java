package kr.yeollimpyo.share;

import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.web.util.HtmlUtils;
import tools.jackson.databind.json.JsonMapper;

/**
 * 빌드된 index.html에 공유 미리보기 정보(Open Graph)와 구조화 데이터(JSON-LD)를 채운다(ADR-0006).
 * 넣는 값은 관리자·공공데이터에서 온 글자라서 전부 이스케이프한다.
 */
public final class SharePage {

    public static final String SITE_NAME = "열림표";
    private static final String BEGIN = "<!--share-meta-->";
    private static final String END = "<!--/share-meta-->";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** @param noIndex 견본이거나 없는 항목. 검색에 올리지 말라고 알린다 */
    public record Meta(String title, String description, String url, String imageUrl, boolean noIndex,
                       @Nullable Map<String, Object> jsonLd) {}

    private SharePage() {}

    public static String render(String indexHtml, Meta meta) {
        String html = replaceTitle(indexHtml, esc(meta.title()) + " | " + SITE_NAME);
        String tags = tags(meta);
        int begin = html.indexOf(BEGIN);
        int end = html.indexOf(END);
        if (begin >= 0 && end > begin) {
            return html.substring(0, begin) + tags + html.substring(end + END.length());
        }
        int head = html.indexOf("</head>");
        return head < 0 ? html : html.substring(0, head) + tags + "\n" + html.substring(head);
    }

    /** 없는 항목일 때: 기본 정보는 그대로 두고 검색에 올리지 말라는 표시만 더한다. */
    public static String notFound(String indexHtml) {
        int head = indexHtml.indexOf("</head>");
        return head < 0 ? indexHtml
                : indexHtml.substring(0, head) + "<meta name=\"robots\" content=\"noindex\" />\n" + indexHtml.substring(head);
    }

    private static String tags(Meta m) {
        StringBuilder b = new StringBuilder();
        b.append(property("og:type", "website")).append('\n');
        b.append(property("og:site_name", SITE_NAME)).append('\n');
        b.append(property("og:locale", "ko_KR")).append('\n');
        b.append(property("og:url", m.url())).append('\n');
        b.append(property("og:image", m.imageUrl())).append('\n');
        b.append(property("og:description", m.description())).append('\n');
        b.append("<meta name=\"description\" content=\"").append(esc(m.description())).append("\" />\n");
        b.append("<meta name=\"twitter:card\" content=\"summary\" />\n");
        b.append("<link rel=\"canonical\" href=\"").append(esc(m.url())).append("\" />\n");
        if (m.noIndex()) {
            b.append("<meta name=\"robots\" content=\"noindex\" />\n");
        }
        if (m.jsonLd() != null) {
            b.append("<script type=\"application/ld+json\">").append(safeJson(m.jsonLd())).append("</script>\n");
        }
        b.append(property("og:title", m.title()));
        return b.toString();
    }

    private static String property(String name, String value) {
        return "<meta property=\"" + name + "\" content=\"" + esc(value) + "\" />";
    }

    /** script 안에서는 HTML 이스케이프가 통하지 않는다. 꺾쇠와 &를 유니코드 표기로 바꿔 태그를 닫지 못하게 한다. */
    private static String safeJson(Map<String, Object> value) {
        return JSON.writeValueAsString(value)
                .replace("<", "\\u003c").replace(">", "\\u003e").replace("&", "\\u0026")
                .replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
    }

    private static String replaceTitle(String html, String escapedTitle) {
        int open = html.indexOf("<title>");
        int close = html.indexOf("</title>");
        if (open < 0 || close < open) {
            return html;
        }
        return html.substring(0, open) + "<title>" + escapedTitle + html.substring(close);
    }

    private static String esc(String value) {
        return HtmlUtils.htmlEscape(value, "UTF-8");
    }
}
