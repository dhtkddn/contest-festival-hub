# 지도 경계 데이터

| 파일 | 내용 | 기준 |
|---|---|---|
| `korea-sigungu-20261001.topo.json` | 시군구 230개 경계(TopoJSON, 159KB). 속성: `code`(시군구 5자리), `name`, `sido`(시도 2자리), `sidoName` | 2026-10-01 |

## 출처와 이용 조건

- 원자료: 통계청 통계지리정보서비스(SGIS, https://sgis.kostat.go.kr)가 **공공누리 제1유형(출처표시)**으로 개방한 행정동 경계.
- 가공본: [vuski/admdongkor](https://github.com/vuski/admdongkor) `ver20261001/HangJeongDong_ver20261001.geojson`. 데이터는 **CC BY 4.0**(저장소의 `LICENSE-DATA`, 2026-12-13 확인).
- 조건은 출처 표시 하나다. 상업적 이용·변형·재배포가 허용된다. 저장소가 요구하는 표기:

  > 본 데이터는 통계청 통계지리정보서비스(SGIS, https://sgis.kostat.go.kr)에서 공공누리 제1유형으로 개방한 행정동 경계를 가공한 것이며(가공: vuski/admdongkor, https://github.com/vuski/admdongkor), CC BY 4.0으로 배포됩니다.

- 우리가 더한 가공: 행정동 3,559개를 시군구 230개로 합치고 선을 단순화했다. 화면 표기는 축제 지도 아래(`FestivalsPage`)와 데이터 출처 화면(9단계)에 둔다.
- SGIS 인증 키(USER_TODO U15)는 필요 없어졌다. 키 없이 받을 수 있는 공개 파일이다.

## 다시 만드는 법 (행정구역이 바뀌었을 때)

원본(34MB)은 저장소에 넣지 않는다. 새 판이 나오면 내려받아 아래 명령으로 다시 만든다.

```bash
curl -LO https://raw.githubusercontent.com/vuski/admdongkor/master/ver20261001/HangJeongDong_ver20261001.geojson
npx -y mapshaper@0.6.102 HangJeongDong_ver20261001.geojson \
  -each 'm=/^(\S+시)(\S+구)$/.exec(sggnm); gu=!!m && sgg.slice(-1)!="0"; code=gu?sgg.slice(0,4)+"0":sgg; name=gu?m[1]:sggnm; sidoName=sidonm' \
  -dissolve2 code copy-fields=name,sido,sidoName \
  -simplify 5% keep-shapes -clean -filter-islands min-area=0.3km2 \
  -rename-layers sigungu \
  -o format=topojson quantization=20000 data/geo/korea-sigungu-20261001.topo.json
cd frontend && npm run gen:map
```

- `-each`: 수원시장안구(41111) 같은 **일반구는 시(41110)로 묶는다**. 축제 데이터의 시군구가 "수원시" 단위이기 때문이다.
- 시군구가 바뀌면 `region` 테이블도 새 마이그레이션으로 맞춘다(V4가 이 파일의 코드·이름으로 만들어졌다). 절차는 9단계 runbook에 옮긴다.

## 알아 둘 것

- **시도는 16개다.** 2026-07-01 광주광역시와 전라남도가 전남광주통합특별시(코드 12)로 합쳐졌다(ADR-0019). 같은 날 인천 자치구도 바뀌었다(제물포구, 영종구, 서해구, 검단구).
- 코드는 행정안전부 행정기관 코드 앞자리다. 행정표준코드(법정동) 공식 파일과의 대조는 아직 하지 못했다(STATUS 미확인).
- 독도는 울릉군(47940)에 들어 있다. 전국 지도에서는 작은 상자에 울릉도와 함께 그리고 독도 위치에 점을 찍는다.
- 3단계 시안에 쓰던 2013년 파일(`skorea_provinces_topo_simple.json`)은 지웠다.
