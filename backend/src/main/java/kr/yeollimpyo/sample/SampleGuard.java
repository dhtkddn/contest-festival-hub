package kr.yeollimpyo.sample;

import kr.yeollimpyo.common.config.AppEnvironment;

/** 견본 데이터는 운영 DB에 절대 넣지 않는다(브리프 5.1.1, 17절). */
public final class SampleGuard {

    private SampleGuard() {}

    public static void check(AppEnvironment environment) {
        if (environment == AppEnvironment.PROD) {
            throw new IllegalStateException("prod 환경에서는 견본 데이터를 만들 수 없습니다. APP_ENVIRONMENT를 확인하세요.");
        }
    }
}
