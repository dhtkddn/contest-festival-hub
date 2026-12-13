// 관리자 흐름을 실제 화면으로 확인한다: 두 단계 로그인 → 현황 → 공모전 등록 → 공개 화면 확인 → 숨김 → 공개에서 사라짐 → 작업 기록.
// 준비: 백엔드(8080)와 웹(5173)을 띄우고, create-admin 명령으로 관리자를 만든다(CLAUDE.md).
// 실행: ADMIN_EMAIL=... ADMIN_PASSWORD=... ADMIN_TOTP_SECRET=<명령이 보여 준 직접 입력 값> node scripts/admin-flow.mjs
// 값은 환경 변수로만 받고 어디에도 적지 않는다. 화면 사진은 SHOT_DIR(기본 /tmp/admin-shots)에 둔다.
import { createHmac } from 'node:crypto'
import { mkdirSync } from 'node:fs'
import { createRequire } from 'node:module'

const require = createRequire(import.meta.url)
const { chromium } = require('playwright')

const WEB = process.env.WEB_URL ?? 'http://localhost:5173'
const SHOTS = process.env.SHOT_DIR ?? '/tmp/admin-shots'
const { ADMIN_EMAIL, ADMIN_PASSWORD, ADMIN_TOTP_SECRET } = process.env
if (!ADMIN_EMAIL || !ADMIN_PASSWORD || !ADMIN_TOTP_SECRET) {
  console.error('ADMIN_EMAIL, ADMIN_PASSWORD, ADMIN_TOTP_SECRET 환경 변수가 필요합니다.')
  process.exit(2)
}

function base32(text) {
  const alphabet = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567'
  let bits = ''
  for (const c of text.replace(/=+$/, '')) bits += alphabet.indexOf(c).toString(2).padStart(5, '0')
  return Buffer.from(bits.match(/.{8}/g).map((b) => parseInt(b, 2)))
}

/** RFC 6238 (SHA-1, 30초, 6자리) */
function totp(secret, at = Date.now()) {
  const counter = Buffer.alloc(8)
  counter.writeBigUInt64BE(BigInt(Math.floor(at / 30_000)))
  const mac = createHmac('sha1', base32(secret)).update(counter).digest()
  const offset = mac[mac.length - 1] & 0xf
  return String((mac.readUInt32BE(offset) & 0x7fffffff) % 1_000_000).padStart(6, '0')
}

function check(condition, message) {
  if (!condition) throw new Error(message)
  console.log('확인:', message)
}

mkdirSync(SHOTS, { recursive: true })
const browser = await chromium.launch()
const title = `흐름 확인용 공모전 ${Date.now()}`
let failed = false

async function login(page) {
  await page.getByLabel('이메일').fill(ADMIN_EMAIL)
  await page.getByLabel('비밀번호').fill(ADMIN_PASSWORD)
  await page.getByRole('button', { name: '다음' }).click()
  // 같은 30초 안의 숫자는 한 번만 쓸 수 있어서(재사용 차단) 두 번째 로그인은 다음 칸을 기다린다
  const wait = 30_000 - (Date.now() % 30_000)
  if (login.used === Math.floor(Date.now() / 30_000)) await page.waitForTimeout(wait + 500)
  login.used = Math.floor(Date.now() / 30_000)
  await page.getByLabel('인증 앱의 6자리 숫자').fill(totp(ADMIN_TOTP_SECRET))
  await page.getByRole('button', { name: '로그인하기' }).click()
}

try {
  for (const width of [360, 1280]) {
    const context = await browser.newContext({ viewport: { width, height: 800 }, deviceScaleFactor: 2 })
    const page = await context.newPage()
    const shot = (name) => page.screenshot({ path: `${SHOTS}/admin-${name}-${width}.png`, fullPage: true })

    await page.goto(`${WEB}/admin`)
    await page.getByRole('heading', { name: '관리자 로그인' }).waitFor()
    await shot('login')
    await login(page)
    await page.getByRole('heading', { name: '현황' }).waitFor()
    check(true, `${width}px: 두 단계 로그인 뒤 현황이 열림`)
    await shot('dashboard')
    const stored = await page.evaluate(() => JSON.stringify({ ...localStorage }) + JSON.stringify({ ...sessionStorage }) + document.cookie)
    check(!/eyJ[A-Za-z0-9_-]{10,}\./.test(stored), '토큰이 브라우저 저장소와 쿠키에 없음')

    if (width === 360) {
      // 등록
      await page.getByRole('link', { name: '공모전', exact: true }).click()
      await page.getByRole('link', { name: '공모전 등록하기' }).click()
      await page.getByLabel('공모전 이름 (필수)').fill(title)
      await page.getByLabel('주최 (필수)').fill('흐름 확인 주최')
      await page.getByLabel('접수 마감일 (필수)').fill('2027-01-31')
      await page.getByRole('checkbox', { name: '고등학생' }).check()
      await page.getByRole('button', { name: '링크 더하기' }).click()
      await page.getByLabel('링크 1 주소 (필수)').fill('https://example.org/apply')
      await shot('contest-form')
      await page.getByRole('button', { name: '공모전 등록하기' }).click()
      await page.getByRole('link', { name: title }).waitFor()
      check(true, '등록한 공모전이 관리자 목록에 나옴')
      await shot('contest-list')
      const id = (await page.getByRole('link', { name: title }).getAttribute('href')).split('/').pop()

      // 공개 화면
      const pub = await context.newPage()
      await pub.goto(`${WEB}/contests/${id}`)
      await pub.getByRole('heading', { name: title }).waitFor()
      check(true, '공개 상세 화면에 그대로 나옴')
      check(await pub.getByText('주최 측 공지를 확인하세요').count() > 0, '비워 둔 칸은 "주최 측 공지를 확인하세요"로 나옴')

      // 틀린 링크는 거절
      await page.getByRole('link', { name: title }).click()
      await page.getByLabel('링크 1 주소 (필수)').fill('javascript:alert(1)')
      await page.getByRole('button', { name: '수정한 내용 저장하기' }).click()
      await page.getByRole('alert').waitFor()
      check(true, 'javascript: 주소는 저장을 거절함')
      await page.getByRole('link', { name: '목록으로' }).click()

      // 숨김
      await page.getByRole('button', { name: `${title} 숨기기` }).click()
      await page.getByRole('button', { name: `${title} 다시 보이기` }).waitFor()
      const res = await pub.request.get(`${WEB}/api/v1/contests/${id}`)
      check(res.status() === 404, '숨기면 공개 조회에서 사라짐(404)')
      await pub.close()

      // 작업 기록
      await page.getByRole('link', { name: '작업 기록' }).click()
      await page.getByText(`공모전 ${id}번 숨김`).waitFor()
      check(await page.getByText(`공모전 ${id}번 등록`).count() === 1, '등록과 숨김이 작업 기록에 남음')
      await shot('audit')
    } else {
      for (const [menu, heading, name] of [['공모전', '공모전', 'contest-list'], ['CSV 등록', 'CSV 등록', 'import'],
        ['죽은 링크', '죽은 링크', 'links'], ['의견함', '의견함', 'feedback']]) {
        await page.getByRole('navigation', { name: '관리 메뉴' }).getByRole('link', { name: menu, exact: true }).click()
        await page.getByRole('heading', { name: heading, level: 1 }).waitFor()
        await page.waitForLoadState('networkidle')
        await shot(name)
      }
    }

    // 가로로 넘치는 화면이 없는지
    const overflow = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
    check(overflow <= 0, `${width}px: 가로로 넘치지 않음`)

    await page.getByRole('button', { name: '로그아웃' }).click()
    await page.getByRole('heading', { name: '관리자 로그인' }).waitFor()
    check(true, `${width}px: 로그아웃하면 로그인 화면으로`)
    await context.close()
  }
  console.log('관리자 흐름 확인 통과')
} catch (e) {
  failed = true
  console.error('실패:', e.message)
} finally {
  await browser.close()
}
process.exit(failed ? 1 : 0)
