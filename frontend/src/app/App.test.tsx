import { render, screen, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { createMemoryRouter } from 'react-router'
import { AppProviders } from './App'
import { routes } from './router'

function renderAt(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  return render(<AppProviders router={router} />)
}

describe('앱 셸', () => {
  it('서비스 이름과 하단 탭 4개를 그린다', () => {
    renderAt('/')

    expect(screen.getByText('열림표')).toBeInTheDocument()
    const nav = screen.getByRole('navigation', { name: '주요 메뉴' })
    const links = within(nav).getAllByRole('link')
    expect(links.map((a) => a.textContent)).toEqual(['홈', '공모전', '축제', '내 정보'])
  })

  it('현재 탭을 aria-current로 알린다', async () => {
    renderAt('/festivals')

    // 화면은 그 주소에 갈 때 내려받는다. 다 받은 뒤에 틀이 그려진다
    const nav = await screen.findByRole('navigation', { name: '주요 메뉴' })
    expect(within(nav).getByRole('link', { name: '축제' })).toHaveAttribute('aria-current', 'page')
  })

  it('없는 주소는 안내 화면을 보여 준다', async () => {
    renderAt('/no-such-page')

    expect(await screen.findByRole('heading', { name: '페이지를 찾을 수 없어요' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '홈으로 가기' })).toHaveAttribute('href', '/')
  })
})
