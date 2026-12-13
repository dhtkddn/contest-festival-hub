// 시도 경계(TopoJSON) → 화면용 SVG 경로(TS 파일). 지도 계산은 빌드 때 한 번만 하고 앱에는 경로 문자열만 싣는다.
// 실행: npm run gen:map  (입력 ../data/geo/skorea_provinces_topo_simple.json, 출력 src/features/festival-map/sidoShapes.generated.ts)
import { readFileSync, writeFileSync } from 'node:fs'
import { geoMercator, geoPath, geoCentroid } from 'd3-geo'
import { feature } from 'topojson-client'

const topo = JSON.parse(readFileSync('../data/geo/skorea_provinces_topo_simple.json', 'utf8'))
const fc = feature(topo, topo.objects.skorea_provinces_geo)

// 파일의 이름 → 행정표준코드(V3 시드)와 줄임 이름
const CODES = {
  서울특별시: ['11', '서울'], 부산광역시: ['26', '부산'], 대구광역시: ['27', '대구'], 인천광역시: ['28', '인천'],
  광주광역시: ['29', '광주'], 대전광역시: ['30', '대전'], 울산광역시: ['31', '울산'], 세종특별자치시: ['36', '세종'],
  경기도: ['41', '경기'], 강원도: ['51', '강원'], 충청북도: ['43', '충북'], 충청남도: ['44', '충남'],
  전라북도: ['52', '전북'], 전라남도: ['46', '전남'], 경상북도: ['47', '경북'], 경상남도: ['48', '경남'],
  제주특별자치도: ['50', '제주'],
}
// 좁은 지역은 이름을 바다 쪽으로 빼고 지시선으로 잇는다(브리프 9.4). 값은 이름을 둘 화면 좌표(viewBox 기준).
const LEADER = { '11': [176, 100], '28': [140, 166], '36': [136, 250], '30': [136, 318], '29': [150, 440], '27': [552, 332], '31': [570, 392], '26': [552, 470] }
// 지시선 없이 이름 자리만 옮기는 곳(경기는 서울을 둘러싸 무게중심이 서울과 겹친다)
const LABEL_AT = { '41': [322, 206] }

const W = 600
const H = 760
const ULLEUNG_LON = 130.5

// 경북에서 울릉도(동경 130.5도 넘는 조각)를 떼어 따로 상자에 그린다
const main = []
let jeju
let ulleung
for (const f of fc.features) {
  const [code, short] = CODES[f.properties.name]
  if (code === '50') { jeju = { ...f, code, short }; continue }
  if (code === '47' && f.geometry.type === 'MultiPolygon') {
    const land = f.geometry.coordinates.filter((poly) => geoCentroid({ type: 'Polygon', coordinates: poly })[0] < ULLEUNG_LON)
    const island = f.geometry.coordinates.filter((poly) => geoCentroid({ type: 'Polygon', coordinates: poly })[0] >= ULLEUNG_LON)
    main.push({ ...f, geometry: { type: 'MultiPolygon', coordinates: land }, code, short })
    if (island.length) ulleung = { type: 'Feature', geometry: { type: 'MultiPolygon', coordinates: island } }
    continue
  }
  main.push({ ...f, code, short })
}

const round = (d) => d.replace(/(\d+\.\d)\d+/g, '$1')
const mainProj = geoMercator().fitExtent([[24, 24], [W - 96, H - 150]], { type: 'FeatureCollection', features: main })
const mainPath = geoPath(mainProj)

// 제주: 왼쪽 아래 상자. 원래 축척을 그대로 써서 크기 비교가 맞게 한다
const JEJU_BOX = { x: 24, y: H - 132, w: 190, h: 100 }
const jejuProj = geoMercator().scale(mainProj.scale()).center(geoCentroid(jeju)).translate([JEJU_BOX.x + JEJU_BOX.w / 2, JEJU_BOX.y + JEJU_BOX.h / 2 + 8])
// 울릉도·독도: 오른쪽 위 상자
const DOKDO = [131.8667, 37.2417]
// 상자는 본토 동해안 바깥에 둔다: 상자 높이 구간에서 본토가 가장 동쪽으로 나온 곳 + 여백
const ISLAND_BOX_Y = 150
const ISLAND_BOX_H = 76
const eastMost = (() => {
  let max = 0
  const walk = (c) => {
    if (typeof c[0] === 'number') {
      const [x, y] = mainProj(c)
      if (y >= ISLAND_BOX_Y - 10 && y <= ISLAND_BOX_Y + ISLAND_BOX_H + 10) max = Math.max(max, x)
    } else c.forEach(walk)
  }
  main.forEach((f) => walk(f.geometry.coordinates))
  return Math.round(max)
})()
const ISLAND_BOX = { x: eastMost + 14, y: ISLAND_BOX_Y, w: W - 8 - (eastMost + 14), h: ISLAND_BOX_H }
// 상자가 좁으니 축척을 줄여 울릉도와 독도가 함께 들어가게 한다(상자 안은 축척이 다르다는 뜻으로 점선 상자)
const islandProj = geoMercator().scale(mainProj.scale() * Math.min(1, (ISLAND_BOX.w - 24) / 90)).center([(130.87 + DOKDO[0]) / 2, 37.4]).translate([ISLAND_BOX.x + ISLAND_BOX.w / 2, ISLAND_BOX.y + ISLAND_BOX.h / 2 + 6])

const shapes = main.map((f) => {
  const [cx, cy] = mainPath.centroid(f)
  const at = LEADER[f.code] ?? LABEL_AT[f.code]
  return {
    code: f.code,
    name: f.short,
    d: round(mainPath(f)),
    anchor: [Math.round(cx), Math.round(cy)],
    label: at ?? [Math.round(cx), Math.round(cy)],
    leader: Boolean(LEADER[f.code]),
  }
})
const jejuPath = geoPath(jejuProj)
const [jx, jy] = jejuPath.centroid(jeju)
shapes.push({ code: '50', name: '제주', d: round(jejuPath(jeju)), anchor: [Math.round(jx), Math.round(jy)], label: [Math.round(jx), Math.round(jy)], leader: false })

const islandPath = geoPath(islandProj)
const dokdo = islandProj(DOKDO).map(Math.round)
const out = `// 생성 파일: scripts/build-sido-map.mjs. 직접 고치지 않는다.
// 경계 원자료: 통계청 SGIS 센서스용 행정구역경계(2013), southkorea/southkorea-maps 경유. 시안 전용(data/geo/README.md).
export interface SidoShape { code: string; name: string; d: string; anchor: [number, number]; label: [number, number]; leader: boolean }
export const MAP_SIZE = { width: ${W}, height: ${H} } as const
export const SIDO_SHAPES: SidoShape[] = ${JSON.stringify(shapes)}
/** 경북에 속하는 울릉도 경로와 독도 위치(오른쪽 위 상자) */
export const ULLEUNG = { d: ${JSON.stringify(ulleung ? round(islandPath(ulleung)) : '')}, dokdo: [${dokdo}] as [number, number] }
export const INSET_BOXES = { jeju: ${JSON.stringify(JEJU_BOX)}, islands: ${JSON.stringify(ISLAND_BOX)} } as const
`
writeFileSync('src/features/festival-map/sidoShapes.generated.ts', out)
console.log(`울릉 상자 x=${ISLAND_BOX.x} w=${ISLAND_BOX.w}`)
console.log(`${shapes.length} 시도, ${Math.round(out.length / 1024)}KB`)

// ---- 시안용 축제 스냅숏: 사용자가 준 초기 데이터(data/initial/festivals.csv) 그대로. 4단계에서 API로 바꾼다 ----
function parseCsv(text) {
  const rows = []
  let row = []
  let cell = ''
  let quoted = false
  for (let i = 0; i < text.length; i++) {
    const ch = text[i]
    if (quoted) {
      if (ch === '"' && text[i + 1] === '"') { cell += '"'; i++ }
      else if (ch === '"') quoted = false
      else cell += ch
    } else if (ch === '"') quoted = true
    else if (ch === ',') { row.push(cell); cell = '' }
    else if (ch === '\n') { row.push(cell.replace(/\r$/, '')); rows.push(row); row = []; cell = '' }
    else cell += ch
  }
  if (cell || row.length) { row.push(cell); rows.push(row) }
  return rows
}
const SHORT_TO_CODE = Object.fromEntries(Object.values(CODES).map(([code, short]) => [short, code]))
const [head, ...rows] = parseCsv(readFileSync('../data/initial/festivals.csv', 'utf8').replace(/^﻿/, ''))
const col = (name) => head.indexOf(name)
const festivals = rows
  .filter((r) => r.length > 1)
  .map((r) => ({
    name: r[col('축제명')],
    sido: SHORT_TO_CODE[r[col('시도')]] ?? null,
    sigungu: r[col('시군구')] || null,
    start: r[col('시작일')] || null,
    end: r[col('종료일')] || null,
  }))
writeFileSync('src/features/festival-map/festivalSnapshot.generated.ts', `// 생성 파일: scripts/build-sido-map.mjs. 사용자가 준 초기 데이터(data/initial/festivals.csv) 그대로이며 시안 전용이다.
export interface FestivalSnapshot { name: string; sido: string | null; sigungu: string | null; start: string | null; end: string | null }
export const FESTIVAL_SNAPSHOT: FestivalSnapshot[] = ${JSON.stringify(festivals, null, 2)}
`)
console.log(`축제 ${festivals.length}건`)
