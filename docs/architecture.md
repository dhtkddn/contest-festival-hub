# 구조도와 서버 자원 계획

## 전체 구조

```mermaid
flowchart TB
    subgraph Client["사용자"]
        W["웹 브라우저 (React PWA)"]
        A["Android 앱 (Capacitor)"]
    end
    subgraph VM["무료 리눅스 VM 1대 (Docker Compose)"]
        N["Nginx<br/>HTTPS, 정적 파일, /api 프록시,<br/>상세 주소는 OG 렌더링으로"]
        subgraph API["Spring Boot API"]
            B["blue"]
            G["green"]
        end
        M[("MySQL 8")]
        R[("Redis<br/>캐시, 리프레시 토큰,<br/>요청 횟수 제한, 스케줄러 잠금")]
        P["Prometheus"]
        GF["Grafana"]
    end
    FCM["Firebase Cloud Messaging"]
    MAIL["메일 발송 서비스 (SMTP)"]
    SEN["Sentry"]
    GA["GA4"]
    MAP["지도 SDK (카카오맵)"]
    BK["서버 밖 백업 저장소 (암호화)"]
    GH["GitHub Actions → GHCR"]

    W -- HTTPS --> N
    A -- HTTPS --> N
    N --> B & G
    B & G --> M & R
    B & G --> FCM & MAIL & SEN
    W -.-> GA & MAP
    P --> B & G
    GF --> P
    M -. 매일 백업 .-> BK
    GH -. 이미지 배포 .-> VM
```

- 배치(알림 발송, 링크 점검, 통계 집계, 모집 글 자동 닫기)는 API 안의 스케줄러로 돌린다. blue/green 두 인스턴스가 동시에 떠 있을 때 겹치지 않게 Redis에 먼저 표시한 쪽만 실행한다(`ScheduleLock`, ADR-0026. 처음 계획한 ShedLock은 쓰지 않았다).
- 관측: Actuator → Prometheus → Grafana. Actuator, Prometheus, Grafana, MySQL, Redis 포트는 외부에 열지 않는다(Grafana는 SSH 터널로 본다).

## 계층 (백엔드)

```
backend/src/main/java/.../
  contest/      api → application → domain → infra
  festival/
  member/
  bookmark/
  notification/
  recruit/      (R2)
  report/       (R2)
  admin/
  common/       오류 응답, 보안, 시간(Clock), 설정
```

## 무중단 배포 흐름

```mermaid
sequenceDiagram
    participant GA as GitHub Actions
    participant S as 서버 deploy.sh
    participant N as Nginx
    GA->>GA: 테스트, 이미지 빌드(arm64), GHCR 푸시
    GA->>S: SSH로 deploy.sh <tag>
    S->>S: 대기 중인 색(예: green)에 새 이미지 실행
    S->>S: /actuator/health/readiness 확인 (최대 60초)
    alt 정상
        S->>N: upstream을 green으로 바꾸고 reload
        S->>S: blue 종료 (진행 중 요청 마친 뒤)
    else 실패
        S->>S: green 종료, blue 유지, 실패 알림
    end
```

## 서버 사양 가정과 메모리 예산

Oracle Cloud Always Free의 Ampere A1은 2026년 6월부터 **2 OCPU, 메모리 12GB**로 줄었다(이전 4 OCPU, 24GB). 공식 문서 확인: https://docs.oracle.com/en-us/iaas/Content/FreeTier/resourceref.htm (2026-12-13 확인). 블록 저장소 200GB, 나가는 데이터 월 10TB.

**ARM(arm64) 서버다.** 모든 이미지를 arm64로 빌드해야 한다(GitHub Actions에서 buildx 다중 아키텍처 또는 arm64 러너).

| 구성 요소 | 메모리 상한 | 근거 |
|---|---|---|
| API blue | 1.0GB (힙 약 650MB) | Spring Boot 4, 조회 위주 |
| API green | (1.0GB) | 배포 중에만 뜸. 평소 합계에서 뺌 |
| MySQL 8 | 1.5GB (buffer pool 768MB) | 공모전 1만 건 + 찜 10만 건 규모에 충분 |
| Redis | 256MB (maxmemory, allkeys-lru는 캐시 DB만) | |
| Nginx | 64MB | |
| Prometheus | 512MB (보존 15일) | |
| Grafana | 256MB | |
| OS, Docker, 여유 | 2GB | |
| **합계(평소)** | **약 5.6GB / 12GB** | 배포 중에는 green이 더해져 약 6.6GB |

- 점검용(staging) 환경은 운영 VM이 아니라 사용자 PC(또는 로컬)에서 Compose 프로필로 띄운다. 운영과 데이터·비밀 값·네트워크가 섞이지 않게 하기 위해서다(ADR-0012).
- 부하 테스트(8단계)는 먼저 로컬 Compose에 서버와 같은 CPU·메모리 제한을 걸고 전후 비교를 한다. 1차 출시 직전(사용자가 없을 때) 실제 무료 서버에서 같은 시나리오를 한 번 더 돌려 브리프 12절 목표(무료 서버 사양에서 p95 200ms)를 확인한다(ADR-0012).

무료 등급 가입이나 자원 확보가 안 될 때의 대안은 `USER_TODO.md` 참고.

## 환경

| 환경 | 용도 | 데이터 |
|---|---|---|
| local | 개발. Mailpit(가짜 메일함) 포함 | 실제 12건 + 견본 200건 |
| staging | 점검용(ZAP, 모의해킹). Compose 프로필, 운영 VM 밖 | 견본 |
| prod | 운영 | 실제만. 견본 가져오기 명령은 prod에서 실행 거부 |
