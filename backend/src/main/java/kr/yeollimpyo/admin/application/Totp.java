package kr.yeollimpyo.admin.application;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * 시간 기반 일회용 번호(TOTP, RFC 6238). 인증 앱(Google Authenticator 등)의 기본값인 SHA-1, 6자리, 30초.
 * 라이브러리 없이 JDK의 HMAC으로 만든다. RFC의 시험 값으로 확인한다(TotpTest).
 */
public final class Totp {

    public static final int STEP_SECONDS = 30;
    private static final int DIGITS = 6;
    private static final String BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    private Totp() {}

    public static byte[] newSecret() {
        byte[] secret = new byte[20];
        new SecureRandom().nextBytes(secret);
        return secret;
    }

    public static long step(long epochSeconds) {
        return epochSeconds / STEP_SECONDS;
    }

    public static String code(byte[] secret, long step) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secret, "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(8).putLong(step).array());
            int offset = hash[hash.length - 1] & 0x0f;
            int binary = ((hash[offset] & 0x7f) << 24) | ((hash[offset + 1] & 0xff) << 16)
                    | ((hash[offset + 2] & 0xff) << 8) | (hash[offset + 3] & 0xff);
            return String.format("%0" + DIGITS + "d", binary % 1_000_000);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * 지금과 앞뒤 한 칸(시계가 30초쯤 어긋난 휴대폰)을 받아 준다.
     *
     * @return 맞은 칸 번호. 틀리면 -1
     */
    public static long matchingStep(byte[] secret, String code, long epochSeconds) {
        if (code == null || !code.matches("\\d{6}")) return -1;
        long now = step(epochSeconds);
        long matched = -1;
        for (long s = now - 1; s <= now + 1; s++) { // 끝까지 돌아, 걸리는 시간으로 어느 칸인지 드러나지 않게 한다
            if (MessageDigest.isEqual(code(secret, s).getBytes(StandardCharsets.US_ASCII),
                    code.getBytes(StandardCharsets.US_ASCII))) {
                matched = s;
            }
        }
        return matched;
    }

    /** 인증 앱에 손으로 넣는 글자(Base32, 채움 문자 없음). */
    public static String base32(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        int buffer = 0;
        int bits = 0;
        for (byte b : bytes) {
            buffer = (buffer << 8) | (b & 0xff);
            bits += 8;
            while (bits >= 5) {
                sb.append(BASE32.charAt((buffer >> (bits - 5)) & 31));
                bits -= 5;
            }
        }
        if (bits > 0) sb.append(BASE32.charAt((buffer << (5 - bits)) & 31));
        return sb.toString();
    }

    /** 인증 앱이 QR이나 링크로 읽는 주소. */
    public static String otpauthUri(String issuer, String account, byte[] secret) {
        String enc = java.net.URLEncoder.encode(issuer, StandardCharsets.UTF_8).replace("+", "%20");
        String acc = java.net.URLEncoder.encode(account, StandardCharsets.UTF_8).replace("+", "%20");
        return "otpauth://totp/" + enc + ":" + acc + "?secret=" + base32(secret) + "&issuer=" + enc
                + "&algorithm=SHA1&digits=6&period=30";
    }
}
