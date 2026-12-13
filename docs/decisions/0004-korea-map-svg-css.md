# ADR-0004 전국 지도는 SVG + CSS 변형으로 만든다

- 상태: 채택 (0단계, 브리프 9.4절이 이미 정한 방향을 기록)
- 문제: 지역 조각이 떠 있는 입체 모형처럼 보여야 하지만, 저사양 Android에서도 부드럽고 화면 낭독기로도 쓸 수 있어야 한다.
- 선택지: (1) three.js 등 WebGL 3D (2) Canvas 2D (3) SVG + CSS 3D 변형(perspective, rotateX) + 옆면은 조각을 아래로 몇 px 복제
- 선택: (3). 경계는 d3-geo로 투영해 SVG path로 만들고, TopoJSON으로 줄인다.
- 이유: SVG 요소마다 `role`, `aria-label`, 키보드 포커스를 줄 수 있다(WebGL·Canvas는 별도 대체 구조가 필요). three.js는 압축 후에도 수백 KB라 첫 화면 목표(Lighthouse 90)를 해친다. CSS transform·opacity 애니메이션은 GPU 합성으로 처리돼 저사양에서도 유리하다.
- 감수한 단점: 진짜 3D가 아니라 회전 시점을 자유롭게 바꿀 수 없다. 필요 없다(장식 회전은 금지 목록).
- 확인할 것(3~4단계): 경계 데이터 이용 조건과 출처 표시, 시도 TopoJSON 압축 후 100KB 이하, 저사양 기기 프레임.
