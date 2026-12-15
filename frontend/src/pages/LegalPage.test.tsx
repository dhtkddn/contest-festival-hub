import { render, screen, within } from '@testing-library/react'
import type { ReactElement } from 'react'
import { MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'
import { OPERATOR } from '../shared/config/operator'
import { PrivacyPage, TermsPage } from './LegalPage'

const show = (page: ReactElement) => render(<MemoryRouter>{page}</MemoryRouter>)

describe('이용약관·개인정보 처리방침', () => {
  it('이용약관에 시행일, 운영자, 문의 주소, 공식 공지 확인 안내가 있다', () => {
    show(<TermsPage />)

    expect(screen.getByRole('heading', { level: 1, name: '이용약관' })).toBeInTheDocument()
    expect(screen.getByText('시행일: 2026년 12월 17일')).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 2, name: '3. 정보의 정확성' })).toBeInTheDocument()
    expect(screen.getByText(/주최 측의 공식 공지를 확인해 주세요/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: OPERATOR.email })).toHaveAttribute('href', `mailto:${OPERATOR.email}`)
    expect(screen.getAllByRole('heading', { level: 2 })).toHaveLength(10)
  })

  it('개인정보 처리방침에 수집 항목, 맡기는 곳과 나라, 보호책임자가 있다', () => {
    show(<PrivacyPage />)

    expect(screen.getByRole('heading', { level: 1, name: '개인정보 처리방침' })).toBeInTheDocument()
    const collected = screen.getByRole('table', { name: '수집하는 항목과 쓰는 목적' })
    expect(within(collected).getByText('이메일, 비밀번호')).toBeInTheDocument()
    const outsourced = screen.getByRole('table', { name: '맡기는 곳과 나라' })
    expect(within(outsourced).getByText('Brevo')).toBeInTheDocument()
    expect(within(outsourced).getByText('일본(오사카)')).toBeInTheDocument()
    expect(screen.getByText('담당: 열림표 운영자')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: OPERATOR.email })).toBeInTheDocument()
    expect(screen.getAllByRole('heading', { level: 2 })).toHaveLength(9)
  })

  it.each([['이용약관', TermsPage], ['개인정보 처리방침', PrivacyPage]])('%s에 채우지 않은 자리가 남아 있지 않다', (_, Page) => {
    const { container } = show(<Page />)

    expect(container.textContent).not.toMatch(/[【】]|TODO|초안/)
    // 운영자 개인의 이름은 싣지 않는다(사용자 결정)
    expect(container.textContent).toContain('열림표 운영자')
    expect(OPERATOR.email).toMatch(/^[^@\s]+@[^@\s]+\.[^@\s]+$/)
  })
})
