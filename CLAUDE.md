# CLAUDE.md

공모전·축제 모아보기 서비스. 전체 요구사항은 `docs/PROJECT_BRIEF.md`, 현재 상태는 `docs/STATUS.md`.

## 세션 시작

1. `docs/PROJECT_BRIEF.md`(0.1절 규칙)와 `docs/STATUS.md`를 읽는다.
2. `git status`, 최근 커밋으로 STATUS와 실제를 맞춘다.
3. 이번 세션 할 일 3~7개를 적고 시작한다.

## 명령 (1단계에서 채운다)

- 백엔드 빌드·테스트: (미정)
- 웹 개발 서버·테스트: (미정)
- 로컬 전체 실행: (미정, `deploy/compose`)

## 폴더

- `backend/` Spring Boot, 도메인 패키지 안에서 api → application → domain → infra
- `frontend/` React + TS (app, pages, features, entities, shared)
- `mobile/` Capacitor, `deploy/` Compose·스크립트, `loadtest/` k6, `data/` 초기 데이터
- `docs/` 문서. 결정은 `docs/decisions/`, 학습 문서는 `docs/study/`

## 규칙

- 테스트 먼저(TDD). 날짜 테스트는 `Clock` 고정.
- 커밋은 Conventional Commits, 기능 브랜치 → PR.
- 비밀 값은 저장소에 넣지 않는다. `.env.example`만.
- 견본 데이터(`is_sample`)는 prod에 넣지 않는다.
- 모르는 값은 지어내지 않는다(null).
- 라이브러리 사용 전 Context7로 현재 문서 확인, 메모는 `docs/notes/libraries.md`.
- 관문 A·B·C(브리프 0.2절)에서 멈추고 사용자 확인.
