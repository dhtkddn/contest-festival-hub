// 시군구 경계(TopoJSON) → 화면용 SVG 경로. 지도 계산은 빌드 때 한 번만 하고 앱에는 경로 문자열만 싣는다.
// 실행: npm run gen:map
//   입력  ../data/geo/korea-sigungu-20261001.topo.json (출처와 만드는 법: data/geo/README.md)
//   출력  src/features/festival-map/sidoShapes.generated.ts   전국 16개 시도(첫 화면에 포함)
//         src/features/festival-map/sigungu/<시도코드>.json    시도를 눌렀을 때만 불러오는 시군구 경로
import { mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { geoMercator, geoPath, geoCentroid, geoArea } from 'd3-geo'
import { feature, merge } from 'topojson-client'

const topo = JSON.parse(readFileSync('../data/geo/korea-sigungu-20261001.topo.json', 'utf8'))
const geoms = topo.objects.sigungu.geometries

// 시도 코드(행정표준코드, V3·V4 시드) → 줄임 이름. 북쪽부터 그리는 순서는 무게중심 위도로 정한다.
const SIDO = {
  '11': '서울', '26': '부산', '27': '대구', '28': '인천', '12': '전남광주', '30': '대전', '31': '울산', '36': '세종',
  '41': '경기', '51': '강원', '43': '충북', '44': '충남', '52': '전북', '47': '경북', '48': '경남', '50': '제주',
}
const ULLEUNG = '47940' // 울릉군(독도 포함)
const ONGJIN = '28720' // 옹진군(백령도 등 서해 먼 섬)

const round = (d) => (d ?? '').replace(/(\d+\.\d)\d+/g, '$1')
const asFeature = (geometry, props = {}) => ({ type: 'Feature', properties: props, geometry })

// ---------- 전국 ----------
const W = 600
const H = 760
// 좁은 지역은 이름을 바다 쪽으로 빼고 지시선으로 잇는다(브리프 9.4). 값은 이름을 둘 화면 좌표(viewBox 기준).
const LEADER = { '11': [176, 100], '28': [128, 170], '36': [136, 262], '30': [136, 326], '27': [552, 332], '31': [570, 392], '26': [552, 470] }
// 지시선 없이 이름 자리만 옮기는 곳(경기는 서울을 둘러싸 무게중심이 서울과 겹친다)
const LABEL_AT = { '41': [322, 206] }

const sidoFeature = (code, skip = []) =>
  asFeature(merge(topo, geoms.filter((g) => g.properties.sido === code && !skip.includes(g.properties.code))), { code })

const mainCodes = Object.keys(SIDO).filter((c) => c !== '50')
const main = mainCodes.map((code) => sidoFeature(code, [ULLEUNG]))
  // 북쪽 조각부터 그려 남쪽 윗면이 북쪽 옆면을 덮게 한다
  .sort((a, b) => geoCentroid(b)[1] - geoCentroid(a)[1])
const jeju = sidoFeature('50')
const ulleung = asFeature(merge(topo, geoms.filter((g) => g.properties.code === ULLEUNG)))

const mainProj = geoMercator().fitExtent([[24, 24], [W - 96, H - 150]], { type: 'FeatureCollection', features: main })
const mainPath = geoPath(mainProj)

// 제주: 왼쪽 아래 상자. 본토와 같은 축척이라 크기 비교가 맞다
const JEJU_BOX = { x: 24, y: H - 132, w: 190, h: 100 }
const jejuProj = geoMercator().scale(mainProj.scale()).center(geoCentroid(jeju)).translate([JEJU_BOX.x + JEJU_BOX.w / 2, JEJU_BOX.y + JEJU_BOX.h / 2 + 8])
// 울릉도·독도: 오른쪽 위 상자. 상자 높이 구간에서 본토가 가장 동쪽으로 나온 곳 바깥에 둔다
const DOKDO = [131.8667, 37.2417]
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
// 상자가 좁아 축척을 줄인다(축척이 다르다는 뜻으로 점선 상자)
const islandProj = geoMercator().scale(mainProj.scale() * Math.min(1, (ISLAND_BOX.w - 24) / 90)).center([(130.87 + DOKDO[0]) / 2, 37.4]).translate([ISLAND_BOX.x + ISLAND_BOX.w / 2, ISLAND_BOX.y + ISLAND_BOX.h / 2 + 6])

const shapes = main.map((f) => {
  const code = f.properties.code
  const [cx, cy] = mainPath.centroid(f).map(Math.round)
  const at = LEADER[code] ?? LABEL_AT[code]
  return { code, name: SIDO[code], d: round(mainPath(f)), anchor: [cx, cy], label: at ?? [cx, cy], leader: Boolean(LEADER[code]) }
})
const jejuPath = geoPath(jejuProj)
const [jx, jy] = jejuPath.centroid(jeju).map(Math.round)
shapes.push({ code: '50', name: '제주', d: round(jejuPath(jeju)), anchor: [jx, jy], label: [jx, jy], leader: false })

const dokdo = islandProj(DOKDO).map(Math.round)
const SOURCE = '통계청 SGIS 행정동 경계(공공누리 1유형)를 가공한 vuski/admdongkor ver20261001(CC BY 4.0)을 시군구로 합치고 단순화'
const out = `// 생성 파일: scripts/build-map.mjs. 직접 고치지 않는다.
// 경계: ${SOURCE}. data/geo/README.md
export interface SidoShape { code: string; name: string; d: string; anchor: [number, number]; label: [number, number]; leader: boolean }
export const MAP_SIZE = { width: ${W}, height: ${H} } as const
export const SIDO_SHAPES: SidoShape[] = ${JSON.stringify(shapes)}
/** 경북에 속하는 울릉도 경로와 독도 위치(오른쪽 위 상자) */
export const ULLEUNG = { d: ${JSON.stringify(round(geoPath(islandProj)(ulleung)))}, dokdo: [${dokdo}] as [number, number] }
export const INSET_BOXES = { jeju: ${JSON.stringify(JEJU_BOX)}, islands: ${JSON.stringify(ISLAND_BOX)} } as const
`
writeFileSync('src/features/festival-map/sidoShapes.generated.ts', out)
console.log(`전국: ${shapes.length} 시도, ${Math.round(out.length / 1024)}KB, 울릉 상자 x=${ISLAND_BOX.x} w=${ISLAND_BOX.w}`)

// ---------- 시도별 시군구 ----------
const SW = 600
const SH = 600
const PAD = 28
const INSET = { w: 150, h: 120 }
// 멀리 떨어진 섬 군은 상자에 따로 그린다. 그대로 두면 본토가 너무 작아진다.
const FAR = { [ULLEUNG]: { corner: 'right', note: '울릉도·독도' }, [ONGJIN]: { corner: 'left', note: '옹진군(서해 섬)' } }

rmSync('src/features/festival-map/sigungu', { recursive: true, force: true })
mkdirSync('src/features/festival-map/sigungu', { recursive: true })
let total = 0
for (const code of Object.keys(SIDO)) {
  const all = geoms.filter((g) => g.properties.sido === code).map((g) => feature(topo, g))
  const near = all.filter((f) => !FAR[f.properties.code])
  const far = all.filter((f) => FAR[f.properties.code])
  // 상자가 있으면 그 모서리 위쪽을 비워 둔다
  const top = far.length ? INSET.h + 16 : PAD
  const proj = geoMercator().fitExtent([[PAD, top], [SW - PAD, SH - PAD]], { type: 'FeatureCollection', features: near })
  const path = geoPath(proj)
  const items = near
    .sort((a, b) => geoCentroid(b)[1] - geoCentroid(a)[1])
    .map((f) => {
      // 이름은 가장 큰 덩어리의 가운데에 둔다(섬이 많은 군에서 이름이 바다에 뜨지 않게)
      const biggest = f.geometry.type === 'MultiPolygon'
        ? f.geometry.coordinates.map((c) => ({ type: 'Polygon', coordinates: c })).sort((a, b) => geoArea(b) - geoArea(a))[0]
        : f.geometry
      const [x, y] = path.centroid(biggest).map(Math.round)
      const [[x0, y0], [x1, y1]] = path.bounds(biggest)
      return { code: f.properties.code, name: f.properties.name, d: round(path(f)), label: [x, y], size: Math.round(Math.min(x1 - x0, y1 - y0)) }
    })
  const insets = far.map((f) => {
    const { corner, note } = FAR[f.properties.code]
    const box = { x: corner === 'right' ? SW - INSET.w - 8 : 8, y: 8, w: INSET.w, h: INSET.h }
    const p = geoMercator().fitExtent([[box.x + 12, box.y + 30], [box.x + box.w - 12, box.y + box.h - 12]], f)
    const ip = geoPath(p)
    return { code: f.properties.code, name: f.properties.name, note, box, d: round(ip(f)), label: [Math.round(box.x + box.w / 2), box.y + 20] }
  })
  const json = JSON.stringify({ sido: code, width: SW, height: SH, items, insets })
  writeFileSync(`src/features/festival-map/sigungu/${code}.json`, json)
  total += json.length
  console.log(`${SIDO[code]}(${code}): 시군구 ${items.length + insets.length}, ${Math.round(json.length / 1024)}KB`)
}
console.log(`시군구 합계 ${Math.round(total / 1024)}KB (시도를 누를 때 하나씩만 받는다)`)
