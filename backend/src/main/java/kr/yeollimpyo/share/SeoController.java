package kr.yeollimpyo.share;

import io.swagger.v3.oas.annotations.Hidden;
import java.util.List;
import kr.yeollimpyo.share.ShareRepository.Entry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 검색 엔진용 주소 목록과 수집 규칙. 주소는 설정의 웹 주소(app.web-base-url)로 만든다. */
@Hidden
@RestController
public class SeoController {

    private final ShareRepository repository;
    private final String baseUrl;

    public SeoController(ShareRepository repository, @Value("${app.web-base-url}") String baseUrl) {
        this.repository = repository;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    @GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public String sitemap() {
        StringBuilder b = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                .append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        for (String path : List.of("/", "/contests", "/festivals")) {
            b.append("  <url><loc>").append(baseUrl).append(path).append("</loc></url>\n");
        }
        append(b, "/contests/", repository.contests());
        append(b, "/festivals/", repository.festivals());
        return b.append("</urlset>\n").toString();
    }

    @GetMapping(value = "/robots.txt", produces = MediaType.TEXT_PLAIN_VALUE)
    public String robots() {
        return """
                User-agent: *
                Allow: /
                Disallow: /api/
                Disallow: /admin
                Disallow: /me
                Disallow: /login
                Disallow: /signup
                Disallow: /unsubscribe

                Sitemap: %s/sitemap.xml
                """.formatted(baseUrl);
    }

    /** 주소에는 숫자 번호와 날짜만 들어가서 XML 이스케이프할 글자가 없다. */
    private void append(StringBuilder b, String prefix, List<Entry> entries) {
        for (Entry e : entries) {
            b.append("  <url><loc>").append(baseUrl).append(prefix).append(e.id()).append("</loc><lastmod>")
                    .append(e.lastModified()).append("</lastmod></url>\n");
        }
    }
}
