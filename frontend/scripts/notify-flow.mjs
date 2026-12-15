// 로컬에서 알림 흐름을 실제로 돌려 본다. 두 번에 나눠 실행한다(사이에 서버의 알림 명령을 돌린다).
//   1) node scripts/notify-flow.mjs prepare   가입·인증·로그인 → 내일 마감 공모전 찜 → 알림 설정 저장 → 의견 보내기
//   2) (backend) APP_CLOCK_FIXED_INSTANT=2026-12-13T09:00:00+09:00 ./gradlew bootRun \
//        --args='--app.command=send-notifications --spring.main.web-application-type=none'
//   3) node scripts/notify-flow.mjs check     Mailpit의 알림 메일 확인 → 수신 거부 화면에서 끄기
// 준비: Compose(Mailpit 포함), 백엔드(local, AUTH_COOKIE_SECURE=false, 고정 시각 2026-12-13T09:00), 웹 개발 서버.
import { createRequire } from 'node:module'
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'

const { chromium } = createRequire(import.meta.url)('playwright')
const WEB = process.env.WEB_URL ?? 'http://127.0.0.1:5173'
const MAILPIT = process.env.MAILPIT_URL ?? 'http://127.0.0.1:8025'
const OUT = new URL('../../docs/design/screenshots/', import.meta.url).pathname
const STATE = `${tmpdir()}/notify-flow.json`
const password = 'local-flow-password'
const phase = process.argv[2]
mkdirSync(OUT, { recursive: true })

async function mail(email, subject) {
  for (let i = 0; i < 40; i++) {
    const list = await (await fetch(`${MAILPIT}/api/v1/search?query=${encodeURIComponent(`to:${email}`)}`)).json()
    const hit = list.messages?.find((m) => m.Subject.includes(subject))
    if (hit) return (await (await fetch(`${MAILPIT}/api/v1/message/${hit.ID}`)).json())
    await new Promise((r) => setTimeout(r, 250))
  }
  throw new Error(`메일이 오지 않았습니다: ${subject}`)
}
const linkIn = (message) => message.Text.match(/https?:\/\/\S+token=\S+/)[0].replace(/^https?:\/\/[^/]+/, WEB)

const browser = await chromium.launch()
const errors = []
const context = await browser.newContext({ viewport: { width: 360, height: 780 }, deviceScaleFactor: 2, locale: 'ko-KR', timezoneId: 'Asia/Seoul' })
const page = await context.newPage()
page.on('console', (m) => m.type() === 'error' && errors.push(m.text()))
page.on('pageerror', (e) => errors.push(e.message))
const shot = (file) => page.screenshot({ path: `${OUT}notify-${file}-360.png`, fullPage: true })

if (phase === 'prepare') {
  const email = `notify-${Date.now()}@example.org`
  await page.goto(`${WEB}/signup`)
  await page.getByLabel('이메일').fill(email)
  await page.getByLabel('비밀번호', { exact: true }).fill(password)
  await page.getByLabel('비밀번호 확인').fill(password)
  await page.getByRole('checkbox', { name: '만 14세 이상이에요.' }).check()
  await page.getByRole('checkbox', { name: '이용약관에 동의해요.' }).check()
  await page.getByRole('checkbox', { name: '개인정보 처리방침에 동의해요.' }).check()
  await page.getByRole('button', { name: '가입하고 확인 메일 받기' }).click()
  await page.goto(linkIn(await mail(email, '이메일 주소를 확인')))
  await page.getByRole('heading', { name: '이메일 확인이 끝났어요' }).waitFor()
  await page.goto(`${WEB}/login`)
  await page.getByLabel('이메일').fill(email)
  await page.getByLabel('비밀번호').fill(password)
  await page.getByRole('button', { name: '로그인하기' }).click()
  await page.getByText(email).waitFor()

  // 내일(D-1) 마감 공모전을 찾아 찜한다. 기본 설정이 하루 전 알림을 켜 둔다
  const list = await (await fetch(`${WEB}/api/v1/contests?size=50`)).json()
  const target = list.items.find((c) => c.dDay === 1) ?? list.items.find((c) => c.dDay === 3)
  if (!target) throw new Error('내일이나 3일 뒤 마감인 공모전이 없습니다. 견본 데이터를 넣어 주세요.')
  await page.goto(`${WEB}/contests/${target.id}`)
  await page.getByRole('button', { name: /찜/ }).first().click()
  await page.waitForTimeout(500)

  await page.goto(`${WEB}/me`)
  await page.getByRole('button', { name: '7일 전' }).click()
  await page.getByRole('button', { name: '알림 설정 저장하기' }).click()
  await page.getByText('저장했어요').waitFor()
  await page.getByRole('heading', { name: '알림' }).scrollIntoViewIfNeeded()
  await shot('settings')

  await page.goto(`${WEB}/feedback`)
  await page.getByRole('button', { name: '일부만 찾았어요' }).click()
  await page.getByLabel('불편했던 점이나 바라는 점').fill('알림 흐름 확인용 의견이에요.')
  await shot('feedback')
  await page.getByRole('button', { name: '의견 보내기' }).click()
  await page.getByRole('heading', { name: '의견을 받았어요' }).waitFor()

  writeFileSync(STATE, JSON.stringify({ email, title: target.title }))
  console.log(`준비 끝: ${email}, 찜한 공모전 "${target.title}" (D-${target.dDay}). 이제 서버에서 send-notifications를 돌리세요.`)
} else if (phase === 'check') {
  const { email, title } = JSON.parse(readFileSync(STATE, 'utf8'))
  const message = await mail(email, '찜한 일정 알림')
  if (!message.Text.includes(title)) throw new Error(`알림 메일에 찜한 공모전이 없습니다:\n${message.Text}`)
  console.log(`알림 메일 받음: "${message.Subject}"\n${message.Text}`)
  const count = (await (await fetch(`${MAILPIT}/api/v1/search?query=${encodeURIComponent(`to:${email} subject:"찜한 일정 알림"`)}`)).json()).messages.length
  console.log(`이 주소로 온 알림 메일 수: ${count}`)

  await page.goto(linkIn(message))
  await page.getByRole('heading', { name: '이메일 알림을 끌까요?' }).waitFor()
  await shot('unsubscribe')
  await page.getByRole('button', { name: '이메일 알림 끄기' }).click()
  await page.getByRole('heading', { name: '이메일 알림을 껐어요' }).waitFor()
  await shot('unsubscribed')
  console.log('수신 거부 통과')
} else {
  throw new Error('prepare 또는 check를 넣어 주세요.')
}
await browser.close()
const unexpected = errors.filter((e) => !e.includes('401'))
console.log(`콘솔 오류 ${errors.length}건 (예상 밖 ${unexpected.length}건)`)
if (unexpected.length > 0) {
  console.log(unexpected.join('\n'))
  process.exit(1)
}
