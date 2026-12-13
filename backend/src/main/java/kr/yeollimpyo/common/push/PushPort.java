package kr.yeollimpyo.common.push;

import java.util.List;

/** 앱 푸시 보내기. 실제 연결은 FcmPushSender(ADR-0023). */
public interface PushPort {

    /** 푸시 서비스 설정이 되어 있는지. 아니면 푸시 수단은 건너뛴다. */
    boolean configured();

    /**
     * @param link 눌렀을 때 열 화면 경로(예: /me/calendar)
     * @return 더는 쓸 수 없는 토큰(앱 삭제 등). 호출한 쪽이 지운다
     * @throws RuntimeException 보내지 못했을 때
     */
    List<String> send(List<String> tokens, String title, String body, String link);
}
