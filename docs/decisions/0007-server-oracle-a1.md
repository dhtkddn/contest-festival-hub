# ADR-0007 서버는 Oracle Cloud Always Free Ampere A1(2 OCPU, 12GB)을 가정한다

- 상태: 채택 (0단계, 가입은 사용자)
- 사실 확인(2026-12-13, 공식 문서): Always Free A1은 월 1,500 OCPU시간·9,000 GB시간, 곧 2 OCPU·12GB. 2026년 6월 15일부터 절반으로 줄었다(이전 4 OCPU·24GB). AMD 마이크로 인스턴스는 1GB 메모리 2대.
- 선택: A1 한 대에 2 OCPU·12GB를 모두 준다. arm64.
- 이유: 브리프의 Compose 구성(API ×2, MySQL, Redis, 모니터링)을 12GB에 담을 수 있다(`architecture.md` 예산 약 6.6GB). AMD 1GB는 MySQL 하나도 버겁다.
- 감수한 단점: 지역에 따라 A1 자원이 없어 생성이 계속 실패하는 경우가 알려져 있다. 무료 전용 계정은 한도를 넘으면 인스턴스가 꺼진다. 대안 두 가지를 `USER_TODO.md`에 적는다. 배포 스크립트는 우분투 계열 VM이면 어디서든 돌게 만든다.
- 영향: 모든 컨테이너 이미지를 arm64로 빌드한다.
