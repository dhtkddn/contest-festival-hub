package kr.yeollimpyo.notification.domain;

/** 알림이 나가는 시점. 공모전은 접수 마감 며칠 전, 축제는 시작 전날. */
public enum Trigger {
    D7(7), D3(3), D1(1), D0(0), FESTIVAL_EVE(1);

    private final int daysBefore;

    Trigger(int daysBefore) {
        this.daysBefore = daysBefore;
    }

    public int daysBefore() {
        return daysBefore;
    }
}
