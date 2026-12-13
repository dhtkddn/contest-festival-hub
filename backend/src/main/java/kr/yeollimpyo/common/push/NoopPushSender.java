package kr.yeollimpyo.common.push;

import java.util.List;

/** 푸시 서비스 설정이 없을 때의 자리 채움(PushConfig가 고른다). 아무것도 보내지 않고, 보냈다고 하지도 않는다. */
public class NoopPushSender implements PushPort {

    @Override
    public boolean configured() {
        return false;
    }

    @Override
    public List<String> send(List<String> tokens, String title, String body, String link) {
        throw new IllegalStateException("푸시 서비스가 설정되지 않았습니다.");
    }
}
