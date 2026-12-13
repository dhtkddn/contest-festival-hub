import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { createMemoryRouter } from 'react-router'
import { AppProviders } from '../app/App'
import { routes } from '../app/router'

describe('축제 전국 지도 시안', () => {
  it('시도 17개를 키보드로 고를 수 있고, 고르면 그 지역 축제 목록과 전국 보기가 나온다', async () => {
    render(<AppProviders router={createMemoryRouter(routes, { initialEntries: ['/festivals'] })} />)

    const pieces = screen.getAllByRole('button', { name: /축제 \d+개$/ })
    expect(pieces.filter((el) => el.tagName === 'path')).toHaveLength(17)

    const seoul = screen.getByRole('button', { name: /^서울 축제/ , pressed: false })
    seoul.focus()
    await userEvent.keyboard('{Enter}')

    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('서울 축제')
    expect(screen.getByRole('button', { name: '전국 보기' })).toBeInTheDocument()

    await userEvent.keyboard('{Escape}')
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('전국 축제 지도')
  })
})
