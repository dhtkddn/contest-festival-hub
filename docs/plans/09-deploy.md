# 9단계 계획: 배포 준비, 장애 대응 문서, 2주 운영 계획

브리프 14절, 14.1절. 완료 조건: "공개 주소에서 동작 또는 USER_TODO 완성. 관문 C".
이 작업 환경에서는 서버에 접속할 수 없다. 그래서 스크립트·워크플로·문서를 모두 만들고 로컬에서 Compose로 전체를 띄워 확인한 뒤, 실제 서버에서 사용자가 실행할 명령을 `USER_TODO.md`에 순서대로 적는다(14.1절 마지막 문단).

| 순서 | 무엇 | 확인 |
|---|---|---|
| 1 | 앱 준비: Prometheus 수치 주소, Sentry, Nginx 뒤에서 요청자 주소 읽기, 일정 겹침 방지, 운영 수치 보강(방문자, 알림 클릭, 의견 처리, 들어온 곳) | `ScheduleLockTest`, `AdminContentIT`, 웹 테스트 |
| 2 | 이미지(웹과 API를 하나로), 운영 Compose, Nginx(HTTPS, 보안 헤더) | 로컬에서 띄워 curl과 실제 브라우저로 |
| 3 | `deploy.sh`(blue/green, 자동 되돌리기), `rollback.sh` | 교체 중 요청 실패 수, 실패 이미지 세 가지 |
| 4 | 인증서 발급·갱신, cron, 디스크 확인 | 발급 실패 때 임시 인증서로 남는지 |
| 5 | `backup.sh`(암호화, 서버 밖), `restore.sh` | 지우고 복구해 행 수 비교. 기록 `backup-restore-record.md` |
| 6 | Prometheus, Grafana 대시보드 | 식마다 값이 나오는지 |
| 7 | `server-init.sh` | 우분투 컨테이너에서(서비스 명령은 흉내) |
| 8 | GitHub Actions: 이미지 올리기와 서버 배포, CI에서 이미지 빌드 확인 | CI 통과(배포 자체는 서버가 없어 못 돌림) |
| 9 | 문서: `deploy.md`, `runbook.md`, `launch-plan.md`, `ops-log.md`, `releases/`, `USER_TODO.md`(명령 순서, 서버 대안) | |
| 10 | 관문 C 보고(브리프 16절) | `gate-C-report.md` |

미리 정한 것(자세한 이유는 ADR-0026)

- 한 이미지에 웹과 API를 함께 담는다. 웹만 따로 바뀌는 일이 없게.
- 잠금 라이브러리를 더하지 않고 Redis `SET NX`로 일정 겹침을 막는다.
- 서버가 죽은 것은 서버 안에서 알 수 없으므로 바깥의 무료 감시 서비스를 쓴다.
- 무료 등급의 사양은 공식 페이지에서 다시 확인한다(2026-12-13).
