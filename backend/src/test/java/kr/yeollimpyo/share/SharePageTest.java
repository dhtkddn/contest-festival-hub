package kr.yeollimpyo.share;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 검토 초점: 관리자가 넣은 값에 태그가 들어 있어도 HTML과 JSON-LD 밖으로 빠져나가지 못한다. */
class SharePageTest {

    static final String INDEX = """
            <html><head><title>열림표</title>
            <!--share-meta-->
            <meta property="og:title" content="열림표" />
            <!--/share-meta-->
            </head><body><div id="root"></div></body></html>
            """;

    @Test
    void itFillsTheTitleAndReplacesTheDefaultTags() {
        String html = SharePage.render(INDEX, new SharePage.Meta("AI 공모전", "12월 20일 마감 · 주최 과기부",
                "https://example.org/contests/1", "https://example.org/og-image.png", false, null));

        assertThat(html).contains("<title>AI 공모전 | 열림표</title>");
        assertThat(html).contains("<meta property=\"og:title\" content=\"AI 공모전\" />");
        assertThat(html).contains("<meta property=\"og:description\" content=\"12월 20일 마감 · 주최 과기부\" />");
        assertThat(html).contains("<link rel=\"canonical\" href=\"https://example.org/contests/1\" />");
        assertThat(html).doesNotContain("content=\"열림표\" />\n<!--/share-meta-->");
        assertThat(html).contains("<div id=\"root\"></div>");
        assertThat(html).doesNotContain("noindex");
    }

    @Test
    void valuesCannotBreakOutOfAttributesOrTheTitle() {
        String evil = "\"><script>alert(1)</script>&</title>";
        String html = SharePage.render(INDEX, new SharePage.Meta(evil, evil, "https://example.org/contests/1",
                "https://example.org/og-image.png", false, null));

        assertThat(html).doesNotContain("<script>alert(1)</script>");
        assertThat(html).contains("&quot;&gt;&lt;script&gt;alert(1)&lt;/script&gt;&amp;&lt;/title&gt;");
    }

    @Test
    void jsonLdCannotCloseItsScriptTag() {
        Map<String, Object> ld = new LinkedHashMap<>();
        ld.put("@type", "Event");
        ld.put("name", "</script><script>alert(1)</script>");
        String html = SharePage.render(INDEX, new SharePage.Meta("제목", "설명", "https://example.org/festivals/1",
                "https://example.org/og-image.png", false, ld));

        assertThat(html).contains("<script type=\"application/ld+json\">");
        assertThat(html).doesNotContain("</script><script>alert(1)");
        assertThat(html).contains("\\u003c/script\\u003e");
    }

    @Test
    void samplesAndMissingPagesAskNotToBeIndexed() {
        String html = SharePage.render(INDEX, new SharePage.Meta("견본", "설명", "https://example.org/contests/9",
                "https://example.org/og-image.png", true, null));
        assertThat(html).contains("<meta name=\"robots\" content=\"noindex\" />");
    }

    @Test
    void aTemplateWithoutTheMarkerStillGetsTheTagsBeforeHeadEnd() {
        String html = SharePage.render("<html><head><title>x</title></head><body></body></html>",
                new SharePage.Meta("제목", "설명", "https://example.org/contests/1", "https://example.org/og-image.png", false, null));
        assertThat(html).contains("<meta property=\"og:title\" content=\"제목\" />\n</head>");
    }

    @Test
    void dollarSignsAndBackslashesInValuesAreKeptAsText() {
        String html = SharePage.render(INDEX, new SharePage.Meta("상금 $1 \\d", "설명", "https://example.org/contests/1",
                "https://example.org/og-image.png", false, null));
        assertThat(html).contains("<title>상금 $1 \\d | 열림표</title>");
    }
}
