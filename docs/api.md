# API 목록 (초안)

규칙: `/api/v1`, 복수 명사, 오류는 RFC 9457 Problem Details, 목록은 커서 방식(`?cursor=&size=20`, ADR-0003), 시각은 ISO 8601 + `+09:00`.
명세는 3단계부터 springdoc으로 자동 생성하고 웹 타입은 명세에서 만든다. 이 문서는 범위 합의용 목록이다.
권한: 공개 = 비회원 가능, 회원 = 로그인, 본인 = 서버에서 소유자 확인, 관리자 = ADMIN + TOTP.

## 공모전

> 목록의 첫 쪽과 건수는 길어도 1분 동안 같은 답을 준다(ADR-0025). 관리자가 등록·수정·숨김 하면 바로 새로 만든다. 마감 임박순의 `cursor`는 8단계에서 모양이 바뀌어 예전 값은 400이 난다.

| 메서드 | 주소 | 권한 | 설명 | 기능 |
|---|---|---|---|---|
| GET | `/contests` | 공개 | 목록. `level, category, participation, mode, hostType, noRegionLimit, age, q, sort(deadline\|latest\|prize), status(open\|upcoming), cursor, size` | CT-01~05 |
| GET | `/contests/calendar?month=2027-01` | 공개 | 목록과 같은 필터, 해당 월 마감 공모전 | CT-13 |
| GET | `/contests/past` | 공개 | 마감 목록, 최근 마감순. `level, category, q, cursor, size` | CT-09 |
| GET | `/contests/{id}` | 공개 | 상세(일정, 링크, 분류, 대상, 계산된 상태·D-day) | CT-07 |
| GET | `/categories` | 공개 | 분야 트리 | CT-03 |
| GET | `/contests/{id}/series-history` | 공개 | 지난 회차 일정 (R3 후보) | CT-11 |

## 축제

| 메서드 | 주소 | 권한 | 설명 | 기능 |
|---|---|---|---|---|
| GET | `/festivals` | 공개 | 목록. `sido, sigungu, from, to, cursor, size` | FE-05 |
| GET | `/festivals/region-counts` | 공개 | `from, to, sido?` → 시도별(또는 해당 시도의 시군구별) 수, 0인 지역 포함, 시군구 모름은 `unknownCount`. `Cache-Control: max-age=300` | FE-01~04 |
| GET | `/festivals/nearby` | 공개 | `lat, lng, radiusKm, from, to`. 좌표는 요청에만 쓰고 저장·로그 안 함 | FE-06 |
| GET | `/festivals/{id}` | 공개 | 상세 | FE-07 |
| GET | `/regions` | 공개 | 시도·시군구 코드와 이름 | FE-05 |

## 인증과 회원

| 메서드 | 주소 | 권한 | 설명 |
|---|---|---|---|
| POST | `/auth/signup` | 공개 | 가입(만 14세 이상 확인 포함), 인증 메일 발송. 횟수 제한 |
| POST | `/auth/email-verifications` | 공개 | 토큰으로 이메일 인증 |
| POST | `/auth/email-verifications/resend` | 공개 | 재발송. 횟수 제한 |
| POST | `/auth/login` | 공개 | 액세스 토큰 응답 + 리프레시 쿠키. 횟수 제한 |
| POST | `/auth/refresh` | 쿠키 | 토큰 회전. 재사용 감지 시 전체 세션 종료 |
| POST | `/auth/logout` | 회원 | |
| POST | `/auth/password-resets` | 공개 | 재설정 메일. 가입 여부와 관계없이 같은 응답 |
| POST | `/auth/password-resets/confirm` | 공개 | 새 비밀번호 |
| GET, PUT | `/me` | 회원 | 닉네임, 학교급, 관심 분야·지역(시도). PUT은 전체 교체(ADR-0020) |
| DELETE | `/me` | 회원 | 탈퇴(비밀번호 재확인) |
| GET, PUT | `/me/notification-settings` | 회원 | 저장 전에는 기본값(ADR-0021) |
| POST, DELETE | `/me/device-tokens` | 회원 | 푸시 토큰 등록·해제. 삭제는 내 토큰만 |
| POST | `/notifications/unsubscribe` | 서명 토큰 | 메일 수신 거부 |

## 찜과 달력

| 메서드 | 주소 | 권한 | 설명 |
|---|---|---|---|
| GET | `/me/bookmarks/ids` | 본인 | 찜한 번호 전부(찜 표시용) |
| GET | `/me/bookmarks/contests`, `/me/bookmarks/festivals` | 본인 | 최근에 찜한 순. 마감·종료된 것 포함, 숨긴 것 제외 |
| PUT | `/me/bookmarks/{type}/{id}` | 본인 | 찜(멱등). type은 `contests`, `festivals`. 300개까지 |
| DELETE | `/me/bookmarks/{type}/{id}` | 본인 | |
| GET | `/me/calendar?month=2027-01` | 본인 | 찜한 공모전의 접수 마감·일정 + 축제 중 그 달에 걸친 것. 날짜 모름은 제외 |
| GET | `/me/calendar.ics` | 서명 토큰 | R3 후보 |

## 참여 (R2)

| 메서드 | 주소 | 권한 | 설명 |
|---|---|---|---|
| GET | `/contests/{id}/recruits` | 공개(연락 수단은 회원만) | |
| POST | `/contests/{id}/recruits` | 회원 | 1인 1공모전 1글, 횟수 제한 |
| PATCH, DELETE | `/recruits/{id}` | 본인 | |
| POST | `/recruits/{id}/reports` | 회원 | 신고, 1인 1회 |
| POST | `/contest-suggestions` | 회원 | 공모전 제보 |
| GET | `/me/recruits` | 본인 | 내 모집 글 |

## 의견, 사용 기록

| 메서드 | 주소 | 권한 | 설명 |
|---|---|---|---|
| POST | `/feedback` | 공개 | `{message, found}`. 한 시간 5번 |
| POST | `/corrections` | 공개 | 정보 제보 `{targetType, targetId, ...}`. R1은 설명·근거 주소, R2부터 항목·올바른 값 추가. 횟수 제한 |
| POST | `/events` | 공개 | 개인 식별 없는 사용 기록 `{anonId, events[≤20]}`. 1분 30번 |

## 관리자 (`/api/v1/admin/**`, 별도 경로·권한)

| 메서드 | 주소 | 설명 |
|---|---|---|
| POST | `/admin/auth/login`, `/admin/auth/totp` | 2단계 로그인(ADR-0022). 비밀번호 → 5분짜리 중간 토큰 → 6자리 숫자 → 30분짜리 관리자 토큰 |
| GET, POST | `/admin/contests` | 목록(숨김 포함), 등록 |
| GET, PUT | `/admin/contests/{id}` | 수정 |
| POST | `/admin/contests/{id}/copy` | 지난 등록 복사 (아직 없음) |
| POST, DELETE | `/admin/contests/{id}/hide` | 숨김, 해제 |
| POST | `/admin/imports/contests` | 본문 `text/csv`(1MB까지). 검증만(`?dryRun=true`, 기본값) 또는 반영(`?dryRun=false`) |
| POST | `/admin/imports/festivals` | 본문 `text/csv`(5MB까지). 공공데이터 축제 가져오기 |
| GET, POST | `/admin/festivals` | 목록, 직접 등록 |
| GET, PUT | `/admin/festivals/{id}` | 수정 |
| POST, DELETE | `/admin/festivals/{id}/hide` | 숨김, 해제 |
| GET | `/admin/link-checks` | 마지막 점검에서 실패한 링크(연속 실패 많은 순) |
| GET, PATCH | `/admin/inbox/feedback` | 의견 목록, 처리 상태 변경. 제보·신고함(corrections, reports, suggestions)은 아직 없음 |
| POST | `/admin/inbox/suggestions/{id}/approve` | 공모전 제보 승인 → 등록 초안 생성 (아직 없음) |
| GET | `/admin/stats` | 운영 수치(회원, 찜, 알림 발송·눌러 들어온 수, 방문자, 의견 상태별 수, 들어온 곳) |
| GET | `/admin/audit-logs` | 관리자 작업 기록 |

## 서버가 직접 그리는 주소 (API 아님)

| 주소 | 설명 |
|---|---|
| `/contests/{id}`, `/festivals/{id}` | 봇과 사람 모두에게 Open Graph·구조화 데이터를 채운 index.html 반환 (ADR-0006, ADR-0022). `APP_WEB_INDEX_HTML`을 줬을 때만. 숨김·없음은 404 |
| `/sitemap.xml`, `/robots.txt` | 숨기지 않았고 견본이 아닌 항목만. `/api/`, `/admin`, `/me` 등은 수집 금지 |
