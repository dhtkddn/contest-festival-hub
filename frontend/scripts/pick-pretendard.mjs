// Pretendard 동적 서브셋 CSS에서 쓰는 굵기(400, 600, 700)의 woff2만 골라 src/shared/styles/pretendard.css로 쓴다.
// 전체 CSS(9가지 굵기, woff 포함)는 535KB라 첫 화면이 무거워진다. pretendard 버전을 올리면 다시 돌린다: npm run gen:font
import { readFileSync, writeFileSync } from 'node:fs'

const WEIGHTS = new Set(['400', '600', '700'])
const from = 'node_modules/pretendard/dist/web/static/pretendard-dynamic-subset.css'
const css = readFileSync(from, 'utf8')
const blocks = css.match(/@font-face\s*{[^}]*}/g) ?? []
const picked = blocks
  .filter((b) => WEIGHTS.has(/font-weight:\s*(\d+)/.exec(b)?.[1] ?? ''))
  .map((b) =>
    b
      .replace(/src:[^;]*;/, (src) => `src: ${/url\([^)]*\.woff2\) format\('woff2'\)/.exec(src)[0]};`)
      .replaceAll('url(./', 'url(pretendard/dist/web/static/'),
  )
const header = `/* 생성 파일(scripts/pick-pretendard.mjs). Pretendard, SIL Open Font License 1.1, https://github.com/orioncactus/pretendard */\n`
writeFileSync('src/shared/styles/pretendard.css', header + picked.join('\n') + '\n')
console.log(`${picked.length} @font-face (of ${blocks.length})`)
