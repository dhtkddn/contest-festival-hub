# 4단계 계획: 축제 조회와 전국 지도 완성

- 목표: 축제 조회 API와 화면, 전국 지도 모형 완성, 내 주변 지도. 3단계에서 미룬 공고 달력, 지난 공모전, 소분류 필터도 함께.
- 완료 조건(브리프 15절): 공공데이터 가져오기 동작 + 공통 조건(테스트, CI, 결정 기록, STATUS, 학습 문서).
- 근거: 브리프 4.1(축제), 9.4(지도), 5.3(수집 규칙), `docs/api.md`, `docs/screens.md` S04~S08.

## 전역 제약

- 모르는 값은 null. 종료일·주소·운영 시간·입장료를 지어내지 않는다.
- 견본은 이름에 "[견본]", prod에서 거부.
- 좌표(내 위치)는 저장·로그하지 않는다.
- 지도: SVG + CSS, 색만으로 구분하지 않음, 같은 내용을 목록으로 항상 제공, 조각마다 키보드·낭독기.

## 검토 초점 (테스트로 고정한 것)

1. 기간 겹침 경계(끝이 from과 같은 날, 시작이 to와 같은 날) → `FestivalQueryIT.regionCountsUsePeriodOverlap`
2. 종료일 모름 → `FestivalPeriodTest`, `FestivalQueryIT`
3. 통합된 시도(29·46 → 12)와 옛 이름 주소 → `FestivalQueryIT.regionsList…`, `PublicFestivalImportIT`
4. 가져오기를 다시 돌려도 늘지 않고, 숨김이 유지됨 → `PublicFestivalImportIT`
5. 주소의 이상한 값(모르는 기간, 거꾸로 된 날짜, 시도 없는 시군구) → `period.test.ts`, `FestivalQueryIT.badInput…`

## 작업

| # | 작업 | 확인 |
|---|---|---|
| 1 | V4: 시군구 230개, 29·46 → 12, 축제 시군구 코드 채우기 | `InitialDataImportIT`(시트 축제 11건이 코드로 연결) |
| 2 | `/regions`, `/festivals/region-counts`, `/festivals`, `/festivals/nearby`, `/festivals/{id}` | `FestivalQueryIT` 13개 |
| 3 | `/contests/calendar`, `/contests/past` | `ContestQueryIT` 3개 추가 |
| 4 | `import-festivals` 명령, 견본 축제 150건 | `PublicFestivalImportIT` 5개, `SampleDataIT` |
| 5 | 경계 데이터 교체, `npm run gen:map`(전국 + 시도별 시군구) | 출처 표기, 묶음 크기 |
| 6 | 지도: API 숫자, 색 단계 계산, 시도 확대 → 시군구, 기간 선택, 주소 상태 | `FestivalsPage.test.tsx`, `tiers.test.ts`, `period.test.ts` |
| 7 | 축제 목록·상세·내 주변 화면 | `Stage4Pages.test.tsx` |
| 8 | 공고 달력, 지난 공모전, 소분류 필터 | `Stage4Pages.test.tsx`, `categorySelection.test.ts`, `monthGrid.test.ts` |
| 9 | 실제 실행 + 360/1280 스크린샷, 코드 리뷰, 문서 | `docs/design/screenshots/`, `docs/design-review.md` |
