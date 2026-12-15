import { render, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryRouter } from 'react-router'
import { AppProviders } from '../app/App'
import { routes } from '../app/router'

const json = (body: unknown) => new Response(JSON.stringify(body), { headers: { 'Content-Type': 'application/json' } })
const emptyList = { items: [], nextCursor: null, totalCount: 0 }

let releaseClosing: () => void = () => {}

beforeEach(() => {
  localStorage.clear()
  vi.stubGlobal('fetch', vi.fn(async (req: Request) => {
    const url = new URL(req.url)
    if (url.pathname !== '/api/v1/contests') return json([])
    if (url.searchParams.get('sort') === 'latest') return json(emptyList)
    // 마감순 목록(이번 주 마감)은 시험이 풀어 줄 때까지 기다린다
    await new Promise<void>((resolve) => { releaseClosing = resolve })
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
})
