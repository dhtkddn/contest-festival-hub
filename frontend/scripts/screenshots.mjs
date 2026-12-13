// 화면 스크린샷: 핵심 화면을 360px·1280px로 찍는다. 콘솔 오류가 있으면 함께 알린다.
// 준비: 로컬 DB + 초기 데이터 + 견본, 백엔드(APP_CLOCK_FIXED_INSTANT=2026-12-13T09:00:00+09:00), npm run dev
// 실행: node scripts/screenshots.mjs [출력 폴더]   (기본 ../docs/design/screenshots)
import { mkdirSync } from 'node:fs'
import { createRequire } from 'node:module'

// 설치된 Playwright를 쓴다(프로젝트 의존성에 넣지 않음, 스크린샷 때만 필요)
const { chromium } = createRequire(import.meta.url)('playwright')

const BASE = process.env.WEB_URL ?? 'http://localhost:5173'
const OUT = process.argv[2] ?? '../docs/design/screenshots'
const DETAIL_ID = process.env.DETAIL_ID ?? '7'
const FESTIVAL_ID = process.env.FESTIVAL_ID ?? '2'

const pages = [
  { name: 'home', path: '/' },
  { name: 'contests', path: '/contests' },
  { name: 'contests-filtered', path: '/contests?level=HIGH&noRegionLimit=true' },
  { name: 'contest-detail', path: `/contests/${DETAIL_ID}` },
  { name: 'contests-calendar', path: '/contests?view=calendar' },
  { name: 'contests-past', path: '/contests/past' },
  { name: 'festivals', path: '/festivals' },
  { name: 'festivals-weekend', path: '/festivals?period=weekend' },
  { name: 'festivals-sido', path: '/festivals?sido=11' },
  { name: 'festivals-sigungu', path: '/festivals?sido=12&sigungu=12820' },
  { name: 'festivals-gyeongbuk', path: '/festivals?sido=47' },
  { name: 'festival-list', path: '/festivals/list?period=this-month' },
  { name: 'festival-detail', path: `/festivals/${FESTIVAL_ID}` },
  { name: 'festivals-nearby', path: '/festivals/nearby' },
]
const viewports = [
  { tag: '360', width: 360, height: 780 },
  { tag: '1280', width: 1280, height: 860 },
]

mkdirSync(OUT, { recursive: true })
const browser = await chromium.launch()
for (const vp of viewports) {
  const context = await browser.newContext({ viewport: { width: vp.width, height: vp.height }, deviceScaleFactor: 2, locale: 'ko-KR' })
  const page = await context.newPage()
  page.on('console', (m) => { if (m.type() === 'error') console.log(`[콘솔 오류 ${vp.tag}] ${page.url()} ${m.text()}`) })
  page.on('pageerror', (e) => console.log(`[페이지 오류 ${vp.tag}] ${page.url()} ${e.message}`))
  for (const p of pages) {
    await page.goto(BASE + p.path, { waitUntil: 'networkidle' })
    await page.evaluate(() => document.fonts.ready)
    await page.screenshot({ path: `${OUT}/${p.name}-${vp.tag}.png` })
  }
  // 지도에서 시도를 눌러 확대되는 도중과 끝난 뒤(전환 350ms)
  await page.goto(BASE + '/festivals', { waitUntil: 'networkidle' })
  await page.getByRole('button', { name: /^경기, 축제/ }).click()
  await page.waitForTimeout(120)
  await page.screenshot({ path: `${OUT}/festivals-zooming-${vp.tag}.png` })
  await page.waitForTimeout(600)
  await page.screenshot({ path: `${OUT}/festivals-zoomed-${vp.tag}.png` })
  // 소분류 필터를 펼친 상태(PC는 왼쪽 필터, 모바일은 시트)
  if (vp.tag === '1280') {
    await page.goto(BASE + '/contests', { waitUntil: 'networkidle' })
    await page.locator('aside').getByRole('button', { name: '과학·공학', exact: true }).click().catch(() => {})
    await page.waitForTimeout(300)
    await page.screenshot({ path: `${OUT}/contests-subcategory-1280.png` })
  }
  // 모바일 필터 시트
  if (vp.tag === '360') {
    await page.goto(BASE + '/contests?level=HIGH', { waitUntil: 'networkidle' })
    await page.getByRole('button', { name: /^필터/ }).click()
    await page.waitForTimeout(300)
    await page.screenshot({ path: `${OUT}/contests-filter-sheet-360.png` })
  }
  await context.close()
}
await browser.close()
console.log('saved to', OUT)
