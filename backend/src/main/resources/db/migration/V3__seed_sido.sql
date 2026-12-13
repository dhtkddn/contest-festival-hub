-- 17개 시도. 행정표준코드(법정동 시도 2자리).
-- 강원특별자치도 51(2023-06-11, 이전 42), 전북특별자치도 52(2024-01-18, 이전 45): KOSIS 안내로 확인.
-- 나머지 코드는 4단계에서 행정표준코드 공식 파일과 다시 대조한다(docs/STATUS.md 미확인).
INSERT INTO region (code, parent_code, name, short_name, level, former_names) VALUES
('11', NULL, '서울특별시', '서울', 'SIDO', NULL),
('26', NULL, '부산광역시', '부산', 'SIDO', NULL),
('27', NULL, '대구광역시', '대구', 'SIDO', NULL),
('28', NULL, '인천광역시', '인천', 'SIDO', NULL),
('29', NULL, '광주광역시', '광주', 'SIDO', NULL),
('30', NULL, '대전광역시', '대전', 'SIDO', NULL),
('31', NULL, '울산광역시', '울산', 'SIDO', NULL),
('36', NULL, '세종특별자치시', '세종', 'SIDO', NULL),
('41', NULL, '경기도', '경기', 'SIDO', NULL),
('51', NULL, '강원특별자치도', '강원', 'SIDO', '강원도'),
('43', NULL, '충청북도', '충북', 'SIDO', NULL),
('44', NULL, '충청남도', '충남', 'SIDO', NULL),
('52', NULL, '전북특별자치도', '전북', 'SIDO', '전라북도'),
('46', NULL, '전라남도', '전남', 'SIDO', NULL),
('47', NULL, '경상북도', '경북', 'SIDO', NULL),
('48', NULL, '경상남도', '경남', 'SIDO', NULL),
('50', NULL, '제주특별자치도', '제주', 'SIDO', '제주도');
