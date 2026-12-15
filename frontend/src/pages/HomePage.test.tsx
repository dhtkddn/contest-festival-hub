import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryRouter } from 'react-router'
import { AppProviders } from '../app/App'
import { routes } from '../app/router'

const json = (body: unknown) => new Response(JSON.stringify(body), { headers: { 'Content-Type': 'application/json' } })
const emptyList = { items: [], nextCursor: null, totalCount: 0 }

let releaseClosing: () => void = () => {}
let hold = true
const screenIs = (wide: boolean) => vi.stubGlobal('matchMedia', () => ({ matches: wide }))

beforeEach(() => {
  localStorage.clear()
  hold = true
  screenIs(false)
  vi.stubGlobal('fetch', vi.fn(async (req: Request) => {
    const url = new URL(req.url)
    if (url.pathname !== '/api/v1/contests') return json([])
    if (url.searchParams.get('sort') === 'latest') return json(emptyList)
    // 마감순 목록(이번 주 마감)은 시험이 풀어 줄 때까지 기다린다
    if (hold) await new Promise<void>((resolve) => { releaseClosing = resolve })
    return json(emptyList)
  }))
})
afterEach(() => vi.unstubAllGlobals())

describe('홈', () => {
  it('이번 주 마감 칸의 높이가 정해지기 전에는 아래 칸을 그리지 않는다(내용이 밀리지 않게)', async () => {
    render(<AppProviders router={createMemoryRouter(routes, { initialEntries: ['/'] })} />)

    expect(await screen.findByRole('heading', { name: '이번 주 마감' })).toBeInTheDocument()
    expect(screen.getByRole('list', { name: '불러오는 중' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: '새로 올라온 공모전' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /지역 축제 찾기/ })).not.toBeInTheDocument()

    releaseClosing()

    expect(await screen.findByText('이번 주 마감하는 공모전이 없어요')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: '새로 올라온 공모전' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /지역 축제 찾기/ })).toBeInTheDocument()
  })

  it('한 번 그린 뒤에는 학교급을 바꿔 다시 불러도 아래 칸이 사라지지 않는다', async () => {
    hold = false
    render(<AppProviders router={createMemoryRouter(routes, { initialEntries: ['/'] })} />)
    expect(await screen.findByRole('link', { name: /지역 축제 찾기/ })).toBeInTheDocument()

    hold = true
    await userEvent.click(screen.getByRole('button', { name: '고등학생' }))

    expect(screen.getByRole('heading', { name: '새로 올라온 공모전' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /지역 축제 찾기/ })).toBeInTheDocument()
    releaseClosing()
  })

  it('이번 주 마감을 못 불러와도 아래 칸은 나온다', async () => {
    hold = false
    vi.stubGlobal('fetch', vi.fn(async (req: Request) => {
      const url = new URL(req.url)
      if (url.pathname === '/api/v1/contests' && url.searchParams.get('sort') !== 'latest') {
        return new Response(JSON.stringify({ title: '오류', status: 400 }), { status: 400, headers: { 'Content-Type': 'application/problem+json' } })
      }
      return json(url.pathname === '/api/v1/contests' ? emptyList : [])
    }))
    render(<AppProviders router={createMemoryRouter(routes, { initialEntries: ['/'] })} />)

    expect(await screen.findByRole('link', { name: /지역 축제 찾기/ })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: '새로 올라온 공모전' })).toBeInTheDocument()
  })

  it('넓은 화면에서는 두 칸이 나란히 있으므로 옆 칸을 기다리게 하지 않는다', async () => {
    screenIs(true)
    render(<AppProviders router={createMemoryRouter(routes, { initialEntries: ['/'] })} />)

    // 이번 주 마감은 아직 불러오는 중이다
    expect(await screen.findByRole('heading', { name: '새로 올라온 공모전' })).toBeInTheDocument()
    expect(screen.queryByText('이번 주 마감하는 공모전이 없어요')).not.toBeInTheDocument()
    releaseClosing()
  })
})
