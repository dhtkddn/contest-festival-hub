package kr.yeollimpyo.notification.domain;

/**
 * 회원의 알림 설정. 저장된 행이 없으면 {@link #DEFAULT}로 본다(ADR-0021).
 *
 * @param pushEnabled 앱 푸시
 * @param emailEnabled 이메일
 * @param d7 공모전 접수 마감 7일 전
 * @param d3 3일 전
 * @param d1 1일 전
 * @param d0 당일
 * @param festivalEve 축제 시작 전날
 */
public record NotificationSettings(boolean pushEnabled, boolean emailEnabled, boolean d7, boolean d3, boolean d1,
                                   boolean d0, boolean festivalEve) {

    /** 찜은 "알려 달라"는 뜻이므로 켠 채로 시작한다. 시점은 3일 전과 전날만(하루에 여러 번 울리지 않게). */
    public static final NotificationSettings DEFAULT = new NotificationSettings(true, true, false, true, true, false, true);

    public boolean wants(Trigger trigger) {
        return switch (trigger) {
            case D7 -> d7;
            case D3 -> d3;
            case D1 -> d1;
            case D0 -> d0;
            case FESTIVAL_EVE -> festivalEve;
        };
    }

    public NotificationSettings withEmailDisabled() {
        return new NotificationSettings(pushEnabled, false, d7, d3, d1, d0, festivalEve);
    }
}
