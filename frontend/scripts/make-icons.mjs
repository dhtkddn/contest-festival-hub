// 홈 화면 아이콘과 공유 미리보기 기본 이미지를 만든다(생성 파일: public/icons/*, public/og-image.png).
// 실행: npm run gen:icons. 글자는 Pretendard(SIL OFL 1.1), 색은 tokens.css의 주 색상.
import { readFileSync, mkdirSync } from 'node:fs'
import { createRequire } from 'node:module'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const require = createRequire(import.meta.url)
const { chromium } = require('playwright')
const root = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const font = readFileSync(resolve(root, 'node_modules/pretendard/dist/web/static/woff2/Pretendard-Bold.woff2')).toString('base64')
const PRIMARY = '#c2410c'

const base = `
  @font-face { font-family: P; font-weight: 700; src: url(data:font/woff2;base64,${font}) format('woff2'); }
  html, body { margin: 0; height: 100%; }
  body { display: flex; font-family: P; font-weight: 700; color: #fff; }
`

/** @param inset 글자 크기 비율. 마스크 아이콘은 가장자리가 잘리므로 글자를 작게 둔다 */
function icon(size, { radius, scale }) {
  return `<style>${base}
    body { align-items: center; justify-content: center; background: transparent; }
    div { display: flex; align-items: center; justify-content: center; width: ${size}px; height: ${size}px;
          border-radius: ${radius}px; background: ${PRIMARY}; font-size: ${Math.round(size * scale)}px; line-height: 1; }
  </style><div>열</div>`
}

const og = `<style>${base}
  body { flex-direction: column; justify-content: center; gap: 28px; padding: 0 96px; box-sizing: border-box; background: ${PRIMARY}; }
  h1 { margin: 0; font-size: 132px; line-height: 1; }
  p { margin: 0; font-size: 46px; line-height: 1.35; }
</style><h1>열림표</h1><p>공모전과 축제를 한곳에서,<br>마감일과 지역으로 찾아요</p>`

const targets = [
  { file: 'icons/icon-192.png', width: 192, height: 192, html: icon(192, { radius: 40, scale: 0.6 }), transparent: true },
  { file: 'icons/icon-512.png', width: 512, height: 512, html: icon(512, { radius: 108, scale: 0.6 }), transparent: true },
  { file: 'icons/icon-maskable-512.png', width: 512, height: 512, html: icon(512, { radius: 0, scale: 0.44 }) },
  { file: 'icons/apple-touch-icon.png', width: 180, height: 180, html: icon(180, { radius: 0, scale: 0.6 }) },
  { file: 'og-image.png', width: 1200, height: 630, html: og },
]

mkdirSync(resolve(root, 'public/icons'), { recursive: true })
const browser = await chromium.launch()
for (const t of targets) {
  const page = await browser.newPage({ viewport: { width: t.width, height: t.height }, deviceScaleFactor: 1 })
  await page.setContent(t.html)
  await page.evaluate(() => document.fonts.ready)
  await page.screenshot({ path: resolve(root, 'public', t.file), omitBackground: Boolean(t.transparent) })
  await page.close()
  console.log('만듦:', t.file)
}
await browser.close()
