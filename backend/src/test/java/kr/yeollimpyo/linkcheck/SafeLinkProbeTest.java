package kr.yeollimpyo.linkcheck;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import kr.yeollimpyo.linkcheck.SafeLinkProbe.Outcome;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 링크 점검이 서버를 내부망 탐색 도구로 만들지 않는지(SSRF). 바깥 사이트에는 요청하지 않는다. */
class SafeLinkProbeTest {

    HttpServer server;
    String base;
    final List<String> hits = new CopyOnWriteArrayList<>();

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        base = "http://127.0.0.1:" + server.getAddress().getPort();
        route("/ok", 200, null);
        route("/gone", 404, null);
        route("/to-ok", 302, "/ok");
        route("/to-metadata", 302, "http://169.254.169.254/latest/meta-data/");
        route("/to-file", 302, "file:///etc/passwd");
        route("/loop", 302, "/loop");
        route("/hop1", 302, "/hop2");
        route("/hop2", 302, "/hop3");
        route("/hop3", 302, "/ok");
        route("/hop0", 302, "/hop1");
        server.createContext("/head-not-allowed", exchange -> {
            hits.add(exchange.getRequestMethod() + " /head-not-allowed");
            exchange.sendResponseHeaders(exchange.getRequestMethod().equals("HEAD") ? 405 : 200, -1);
            exchange.close();
        });
        server.start();
    }

    void route(String path, int status, String location) {
        server.createContext(path, exchange -> {
            hits.add(exchange.getRequestMethod() + " " + path);
            if (location != null) exchange.getResponseHeaders().add("Location", location);
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    /** 시험 서버(루프백)만 추가로 허용하고 나머지 규칙은 그대로 둔 점검기. */
    SafeLinkProbe lenient() {
        return new SafeLinkProbe(a -> a.isLoopbackAddress() || SafeLinkProbe.isPublicAddress(a), false);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://127.0.0.1/", "http://localhost/", "http://[::1]/", "http://0.0.0.0/",
            "http://10.0.0.5/", "http://172.16.3.4/", "http://192.168.0.1/admin",
            "http://169.254.169.254/latest/meta-data/", "http://100.64.1.1/",
            "http://[fc00::1]/", "http://[fe80::1]/", "http://[::ffff:127.0.0.1]/", "http://[::ffff:10.0.0.1]/",
            "http://2130706433/", "http://0x7f.0.0.1/", "http://017700000001/",
            "ftp://example.org/file", "file:///etc/passwd", "gopher://example.org/", "javascript:alert(1)",
            "http://user:pass@127.0.0.1/", "http://example.org:8080/", "http://example.org:22/", "https://example.org:6379/",
            "not a url", "", "http:///nohost"
    })
    void refusesInternalAddressesOddSchemesAndOddPortsWithoutSendingAnything(String url) {
        assertThat(new SafeLinkProbe().check(url).outcome()).isEqualTo(Outcome.BLOCKED);
    }

    @Test
    void theRealRulesBlockTheLocalTestServerToo() {
        assertThat(new SafeLinkProbe().check(base + "/ok").outcome()).isEqualTo(Outcome.BLOCKED);
        assertThat(hits).isEmpty();
    }

    @Test
    void publicAddressRuleCoversTheEdges() throws Exception {
        assertThat(SafeLinkProbe.isPublicAddress(InetAddress.getByName("8.8.8.8"))).isTrue();
        assertThat(SafeLinkProbe.isPublicAddress(InetAddress.getByName("2001:4860:4860::8888"))).isTrue();
        for (String blocked : List.of("100.127.255.255", "198.18.0.1", "240.0.0.1", "255.255.255.255", "224.0.0.1",
                "172.31.255.255", "fd12:3456::1", "2002:7f00:1::", "64:ff9b::7f00:1", "::")) {
            assertThat(SafeLinkProbe.isPublicAddress(InetAddress.getByName(blocked))).as(blocked).isFalse();
        }
        assertThat(SafeLinkProbe.isPublicAddress(InetAddress.getByName("172.32.0.1"))).isTrue();
        assertThat(SafeLinkProbe.isPublicAddress(InetAddress.getByName("100.128.0.1"))).isTrue();
    }

    @Test
    void reportsAliveAndDeadLinks() {
        assertThat(lenient().check(base + "/ok")).isEqualTo(new SafeLinkProbe.Result(Outcome.OK, 200));
        assertThat(lenient().check(base + "/gone")).isEqualTo(new SafeLinkProbe.Result(Outcome.HTTP_ERROR, 404));
        assertThat(lenient().check(base + "/to-ok").alive()).isTrue();
        assertThat(hits).doesNotContain("GET /ok");
    }

    @Test
    void fallsBackToGetWhenHeadIsNotAllowed() {
        assertThat(lenient().check(base + "/head-not-allowed").alive()).isTrue();
        assertThat(hits).containsExactly("HEAD /head-not-allowed", "GET /head-not-allowed");
    }

    @Test
    void aRedirectToAnInternalAddressOrAnotherSchemeIsNotFollowed() {
        assertThat(lenient().check(base + "/to-metadata").outcome()).isEqualTo(Outcome.BLOCKED);
        assertThat(lenient().check(base + "/to-file").outcome()).isEqualTo(Outcome.BLOCKED);
        assertThat(hits).containsExactly("HEAD /to-metadata", "HEAD /to-file");
    }

    @Test
    void followsAtMostThreeRedirects() {
        assertThat(lenient().check(base + "/hop1").alive()).as("3번은 따라간다").isTrue();
        hits.clear();
        assertThat(lenient().check(base + "/hop0").outcome()).as("4번째는 안 따라간다").isEqualTo(Outcome.TOO_MANY_REDIRECTS);
        assertThat(lenient().check(base + "/loop").outcome()).isEqualTo(Outcome.TOO_MANY_REDIRECTS);
        assertThat(hits.stream().filter(h -> h.endsWith("/loop")).count()).isEqualTo(SafeLinkProbe.MAX_REDIRECTS + 1);
    }

    @Test
    void aRedirectWithRawKoreanOrSpacesIsStillFollowed() {
        assertThat(SafeLinkProbe.encodeIllegal("/공고 보기?id=1&q=a%20b#top")).isEqualTo("/%EA%B3%B5%EA%B3%A0%20%EB%B3%B4%EA%B8%B0?id=1&q=a%20b#top");
        // 실제 서버는 UTF-8 바이트를 그대로 보내고, 클라이언트는 그것을 ISO-8859-1 글자로 읽는다
        String asReceived = new String("/공고 보기".getBytes(java.nio.charset.StandardCharsets.UTF_8), java.nio.charset.StandardCharsets.ISO_8859_1);
        assertThat(SafeLinkProbe.encodeIllegal(asReceived)).isEqualTo("/%EA%B3%B5%EA%B3%A0%20%EB%B3%B4%EA%B8%B0");
        route("/to-korean", 302, asReceived);
        route("/공고 보기", 200, null);
        assertThat(lenient().check(base + "/to-korean").alive()).isTrue();
    }

    @Test
    void permittedLooksAtEveryResolvedAddress() {
        SafeLinkProbe probe = new SafeLinkProbe();
        assertThat(probe.permitted(URI.create("http://localhost/"))).isFalse();
        assertThat(probe.permitted(URI.create("https://name-that-does-not-resolve.invalid/"))).isFalse();
    }
}
