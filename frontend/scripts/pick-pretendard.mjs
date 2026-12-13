// Pretendard 가변 글꼴의 동적 서브셋 CSS를 src/shared/styles/pretendard.css로 옮겨 쓴다.
// 가변 글꼴은 한 파일에 모든 굵기가 들어 있어, 굵기 3개(400, 600, 700)를 따로 받던 때보다
// @font-face 수가 1/3이다(첫 화면을 막는 CSS가 작아지고 글꼴 요청 수가 준다. 8단계 측정: docs/performance).
// 글꼴 이름은 그대로 'Pretendard'로 둔다. pretendard 버전을 올리면 다시 돌린다: npm run gen:font
import { readFileSync, writeFileSync } from 'node:fs'

const from = 'node_modules/pretendard/dist/web/variable/pretendardvariable-dynamic-subset.css'
const css = readFileSync(from, 'utf8')
const blocks = css.match(/@font-face\s*{[^}]*}/g) ?? []
const picked = blocks.map((b) =>
  b
    .replace("font-family: 'Pretendard Variable'", "font-family: 'Pretendard'")
    .replace(/src:[^;]*;/, (src) => `src: ${/url\([^)]*\.woff2\) format\('woff2-variations'\)/.exec(src)[0]};`)
    .replaceAll('url(./', 'url(pretendard/dist/web/variable/'),
)
const header = `/* 생성 파일(scripts/pick-pretendard.mjs). Pretendard, SIL Open Font License 1.1, https://github.com/orioncactus/pretendard */\n`
writeFileSync('src/shared/styles/pretendard.css', header + picked.join('\n') + '\n')
console.log(`${picked.length} @font-face`)
