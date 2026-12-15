// 로컬에서 회원 흐름을 실제로 돌려 본다: 가입 → Mailpit의 메일 → 인증 → 로그인 → 찜 → 내 달력 → 비밀번호 재설정 → 탈퇴.
// 준비: Compose(Mailpit 포함), 백엔드(local, AUTH_COOKIE_SECURE=false), 웹 개발 서버.
// 실행: node scripts/member-flow.mjs  (화면은 docs/design/screenshots/member-*.png)
import { createRequire } from 'node:module'
import { mkdirSync } from 'node:fs'

const { chromium } = createRequire(import.meta.url)('playwright')
const WEB = process.env.WEB_URL ?? 'http://127.0.0.1:5173'
const MAILPIT = process.env.MAILPIT_URL ?? 'http://127.0.0.1:8025'
const OUT = new URL('../../docs/design/screenshots/', import.meta.url).pathname
const email = `flow-${Date.now()}@example.org`
const password = 'local-flow-password'
const newPassword = 'local-flow-password-2'
mkdirSync(OUT, { recursive: true })

/** Mailpit에서 이 주소로 온 메일 중 제목에 subject가 든 것의 본문 링크를 꺼낸다. */
async function linkFromMail(subject) {
  for (let i = 0; i < 40; i++) {
    const list = await (await fetch(`${MAILPIT}/api/v1/search?query=${encodeURIComponent(`to:${email}`)}`)).json()
    const hit = list.messages?.find((m) => m.Subject.includes(subject))
    if (hit) {
      const message = await (await fetch(`${MAILPIT}/api/v1/message/${hit.ID}`)).json()
      const link = message.Text.match(/https?:\/\/\S+token=[\w-]+/)?.[0]
      if (!link) throw new Error(`메일에 링크가 없습니다: ${message.Text}`)
      console.log(`메일 받음: "${hit.Subject}"`)
      return link.replace(/^https?:\/\/[^/]+/, WEB)
    }
    await new Promise((r) => setTimeout(r, 250))
  }
  throw new Error(`메일이 오지 않았습니다: ${subject}`)
}

const browser = await chromium.launch()
const errors = []
for (const [name, viewport] of [['360', { width: 360, height: 780 }], ['1280', { width: 1280, height: 900 }]]) {
  const first = name === '360'
  const context = await browser.newContext({ viewport, deviceScaleFactor: 2, locale: 'ko-KR', timezoneId: 'Asia/Seoul' })
  const page = await context.newPage()
  page.on('console', (m) => m.type() === 'error' && errors.push(`${name}: ${m.text()}`))
  page.on('pageerror', (e) => errors.push(`${name}: ${e.message}`))
  const shot = (file) => page.screenshot({ path: `${OUT}member-${file}-${name}.png`, fullPage: true })
  const login = async (pw) => {
    await page.goto(`${WEB}/login`)
    await page.getByLabel('이메일').fill(email)
    await page.getByLabel('비밀번호').fill(pw)
    await page.getByRole('button', { name: '로그인하기' }).click()
  }

  if (first) {
    await page.goto(`${WEB}/me`)
    await page.getByText('로그인이 필요해요').waitFor()
    await shot('guest')

    await page.goto(`${WEB}/signup`)
    await page.getByLabel('이메일').fill(email)
    await page.getByLabel('비밀번호', { exact: true }).fill(password)
    await page.getByLabel('비밀번호 확인').fill(password)
    await page.getByRole('checkbox', { name: '만 14세 이상이에요.' }).check()
    await page.getByRole('checkbox', { name: '이용약관에 동의해요.' }).check()
    await page.getByRole('checkbox', { name: '개인정보 처리방침에 동의해요.' }).check()
    await shot('signup')
    await page.getByRole('button', { name: '가입하고 확인 메일 받기' }).click()
    await page.getByRole('heading', { name: '메일함을 확인해 주세요' }).waitFor()
    await shot('signup-sent')

    // 인증 전 로그인은 거절된다
    await login(password)
    await page.getByText('이메일 인증이 아직 끝나지 않았어요').waitFor()
    await shot('login-not-verified')

    await page.goto(await linkFromMail('이메일 주소를 확인'))
    await page.getByRole('heading', { name: '이메일 확인이 끝났어요' }).waitFor()
    await shot('verified')
  } else {
    await page.goto(`${WEB}/signup`)
    await shot('signup')
    await page.goto(`${WEB}/login`)
    await shot('login')
  }

  await login(first ? password : newPassword)
  await page.getByText(email).waitFor()
  if (first) {
    await page.getByRole('button', { name: '초등학생' }).click()
    await page.getByRole('button', { name: '서울', exact: true }).click()
    await page.getByRole('button', { name: '저장하기' }).click()
    await page.getByText('저장했어요').waitFor()
  }
  await page.getByRole('group', { name: '관심 분야' }).getByRole('button').first().waitFor()
  await shot('me')

  // 새로 고침해도 로그인이 유지된다(리프레시 쿠키)
  await page.reload()
  await page.getByText(email).waitFor()

  if (first) {
    // 공모전 하나, 축제 하나를 찜한다
    await page.goto(`${WEB}/contests`)
    await page.locator('main li a').first().click()
    await page.getByRole('button', { name: '찜하기' }).click()
    await page.getByRole('button', { name: '찜했어요' }).waitFor()
    await shot('contest-bookmarked')
    await page.goto(`${WEB}/festivals/list`)
    await page.locator('main li a').first().click()
    await page.getByRole('button', { name: '찜하기' }).click()
    await page.getByRole('button', { name: '찜했어요' }).waitFor()
  }

  await page.goto(`${WEB}/me/bookmarks`)
  await page.getByText(/찜 \d+건/).waitFor()
  await shot('bookmarks')
  await page.getByRole('tab', { name: '축제' }).click()
  await page.getByText(/찜 \d+건/).waitFor()
  await shot('bookmarks-festivals')

  await page.goto(`${WEB}/me/calendar`)
  await page.getByRole('heading', { name: /\d+년 \d+월/ }).waitFor()
  await page.getByText(/일정 \d+건/).first().waitFor()
  await shot('calendar')

  if (first) {
    // 로그아웃 → 비밀번호 재설정 → 옛 비밀번호는 거절, 새 비밀번호로 로그인
    await page.goto(`${WEB}/me`)
    await page.getByRole('button', { name: '로그아웃' }).click()
    await page.waitForURL(`${WEB}/`)
    await page.goto(`${WEB}/password-reset`)
    await page.getByLabel('이메일').fill(email)
    await page.getByRole('button', { name: '재설정 메일 받기' }).click()
    await page.getByText('가입된 주소라면').waitFor()
    await shot('reset-sent')
    await page.goto(await linkFromMail('비밀번호를 다시'))
    await page.getByLabel('새 비밀번호').fill(newPassword)
    await page.getByRole('button', { name: '비밀번호 바꾸기' }).click()
    await page.getByText('비밀번호를 바꿨어요').waitFor()
    await login(password)
    await page.getByText('이메일 또는 비밀번호가 맞지 않아요').waitFor()
  } else {
    // 탈퇴하면 비회원 화면으로 돌아가고 다시 로그인할 수 없다
    await page.goto(`${WEB}/me`)
    await page.getByRole('button', { name: '탈퇴하기' }).click()
    await page.getByLabel('비밀번호 확인').fill(newPassword)
    await shot('withdraw')
    await page.getByRole('button', { name: '탈퇴하고 내 정보 지우기' }).click()
    await page.waitForURL(`${WEB}/`)
    await login(newPassword)
    await page.getByText('이메일 또는 비밀번호가 맞지 않아요').waitFor()
  }
  await context.close()
  console.log(`${name}px 흐름 통과`)
}
await browser.close()
if (errors.length) {
  // 401·403·400은 흐름에 일부러 넣은 거절이다(인증 전 로그인, 옛 비밀번호 등)
  const unexpected = errors.filter((e) => !/status of (400|401|403)/.test(e))
  console.log(`콘솔 오류 ${errors.length}건 (예상 밖 ${unexpected.length}건)`)
  unexpected.forEach((e) => console.log('  ' + e))
  if (unexpected.length) process.exit(1)
}
