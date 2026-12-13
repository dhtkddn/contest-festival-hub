package kr.yeollimpyo.linkcheck;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.function.Predicate;

/**
 * 저장된 링크가 살아 있는지 한 번 물어본다(브리프 11절: SSRF 방어).
 *
 * <ul>
 *   <li>http, https만. 주소에 계정 정보(user@)가 있거나 기본 포트가 아니면 거절</li>
 *   <li>이름을 풀어 나온 주소가 하나라도 내부망·루프백·링크로컬(클라우드 메타데이터 169.254.169.254 포함)이면 거절</li>
 *   <li>리다이렉트는 자동으로 따라가지 않고, 한 번마다 같은 검사를 다시 한 뒤 최대 3번만 따라간다</li>
 *   <li>본문은 읽지 않는다(HEAD, 안 되면 GET 후 버림). 응답 내용을 어디에도 돌려주지 않는다</li>
 * </ul>
 */
public class SafeLinkProbe {

    public static final int MAX_REDIRECTS = 3;

    /** @param status HTTP 상태. 요청을 보내지 못했으면 0 */
    public record Result(Outcome outcome, int status) {
        public boolean alive() {
            return outcome == Outcome.OK;
        }
    }

    public enum Outcome { OK, HTTP_ERROR, BLOCKED, TOO_MANY_REDIRECTS, UNREACHABLE }

    private final HttpClient client;
    private final Predicate<InetAddress> allowed;
    private final boolean defaultPortsOnly;

    public SafeLinkProbe() {
        this(SafeLinkProbe::isPublicAddress, true);
    }

    /** 테스트에서 로컬 시험 서버를 쓰려고 주소 규칙과 포트 규칙을 바꿔 끼운다. */
    SafeLinkProbe(Predicate<InetAddress> allowed, boolean defaultPortsOnly) {
        this.allowed = allowed;
        this.defaultPortsOnly = defaultPortsOnly;
        this.client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER) // 리다이렉트는 직접 검사하며 따라간다
                .proxy(HttpClient.Builder.NO_PROXY) // 프록시를 거치면 주소 검사가 소용없어지므로 항상 직접 연결
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    public Result check(String url) {
        URI uri;
        try {
            uri = new URI(url.strip());
        } catch (URISyntaxException | NullPointerException e) {
            return new Result(Outcome.BLOCKED, 0);
        }
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            if (!permitted(uri)) return new Result(Outcome.BLOCKED, 0);
            HttpResponse<Void> response;
            try {
                response = send(uri, "HEAD");
                if (response.statusCode() == 405 || response.statusCode() == 403 || response.statusCode() == 501) {
                    response = send(uri, "GET"); // HEAD를 막아 둔 사이트
                }
            } catch (IOException e) {
                return new Result(Outcome.UNREACHABLE, 0);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return new Result(Outcome.UNREACHABLE, 0);
            }
            int status = response.statusCode();
            if (status >= 300 && status < 400) {
                String location = response.headers().firstValue("Location").orElse(null);
                if (location == null) return new Result(Outcome.HTTP_ERROR, status);
                try {
                    uri = uri.resolve(encodeIllegal(location.strip()));
                } catch (IllegalArgumentException e) {
                    return new Result(Outcome.BLOCKED, status);
                }
                continue;
            }
            return new Result(status < 400 ? Outcome.OK : Outcome.HTTP_ERROR, status);
        }
        return new Result(Outcome.TOO_MANY_REDIRECTS, 0);
    }

    /**
     * Location에 한글이나 빈칸이 그대로 들어 있는 사이트가 많다. 그런 글자만 퍼센트 표기로 바꾼다.
     * HTTP 클라이언트는 헤더를 ISO-8859-1로 읽으므로, 모든 글자가 그 범위면 서버가 보낸 바이트를 그대로 되살려 쓴다.
     */
    static String encodeIllegal(String location) {
        boolean rawBytes = location.chars().allMatch(c -> c <= 0xff);
        byte[] bytes = location.getBytes(rawBytes ? java.nio.charset.StandardCharsets.ISO_8859_1
                : java.nio.charset.StandardCharsets.UTF_8);
        StringBuilder b = new StringBuilder();
        for (byte raw : bytes) {
            int c = raw & 0xff;
            if (c <= 0x20 || c >= 0x7f || "\"<>\\^`{|}".indexOf(c) >= 0) {
                b.append('%').append(Character.toUpperCase(Character.forDigit(c >> 4, 16)))
                        .append(Character.toUpperCase(Character.forDigit(c & 0xf, 16)));
            } else {
                b.append((char) c);
            }
        }
        return b.toString();
    }

    private HttpResponse<Void> send(URI uri, String method) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(uri)
                .method(method, HttpRequest.BodyPublishers.noBody())
                .timeout(Duration.ofSeconds(8))
                .header("User-Agent", "link-check/1.0")
                .build();
        return client.send(request, HttpResponse.BodyHandlers.discarding());
    }

    boolean permitted(URI uri) {
        String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) return false;
        if (uri.getRawUserInfo() != null || uri.getHost() == null) return false;
        int port = uri.getPort();
        if (defaultPortsOnly && port != -1 && port != (scheme.equalsIgnoreCase("https") ? 443 : 80)) return false;
        try {
            // JVM이 이름 풀이 결과를 잠깐 기억하므로(기본 30초) 바로 뒤의 연결도 여기서 본 주소로 간다
            InetAddress[] addresses = InetAddress.getAllByName(uri.getHost());
            if (addresses.length == 0) return false;
            for (InetAddress address : addresses) {
                if (!allowed.test(address)) return false;
            }
            return true;
        } catch (UnknownHostException e) {
            return false;
        }
    }

    /** 바깥 인터넷의 주소인지. 애매하면 막는다. */
    static boolean isPublicAddress(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        byte[] b = address.getAddress();
        if (address instanceof Inet4Address) {
            int first = b[0] & 0xff;
            int second = b[1] & 0xff;
            if (first == 0 || first >= 240) return false;                      // 0.0.0.0/8, 예약·브로드캐스트
            if (first == 100 && second >= 64 && second <= 127) return false;    // 100.64.0.0/10 통신사 내부(CGNAT)
            if (first == 192 && second == 0 && (b[2] & 0xff) == 0) return false; // 192.0.0.0/24
            if (first == 198 && (second == 18 || second == 19)) return false;   // 198.18.0.0/15 시험용
            return true;
        }
        if (address instanceof Inet6Address v6) {
            if (v6.isIPv4CompatibleAddress()) return false;
            if ((b[0] & 0xfe) == 0xfc) return false;                            // fc00::/7 내부망
            if ((b[0] & 0xff) == 0x20 && (b[1] & 0xff) == 0x02) return false;   // 2002::/16 6to4(안에 IPv4가 들어 있다)
            if ((b[0] & 0xff) == 0x00 && (b[1] & 0xff) == 0x64 && (b[2] & 0xff) == 0xff && (b[3] & 0xff) == 0x9b) {
                return false;                                                   // 64:ff9b::/96 NAT64
            }
            return true;
        }
        return false;
    }
}
