import { render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { createMemoryRouter } from 'react-router'
import { AppProviders } from '../app/App'
import { routes } from '../app/router'
import type { Schemas } from '../shared/api/client'

const detail: Schemas['ContestDetail'] = {
  id: 7, title: '전국 학생 발명 공모전', roundNo: null, hostName: '특허청', organizerName: null,
  status: 'OPEN', dDay: 0, applyStart: '2026-12-01T00:00:00+09:00', applyEndDate: '2026-12-13', applyEndTime: '18:00:00',
  firstCome: false, targets: ['MIDDLE', 'HIGH'], categories: [], participation: ['INDIVIDUAL'], hostTypes: ['GOV'],
  progressMode: null, teamMin: null, teamMax: null, recruitCount: null, ageMin: null, ageMax: null,
  regionRestrictionText: null, affiliationRestricted: false, affiliationText: null, eligibilityRaw: null,
  totalPrizeKrw: null, benefits: null, applyMethod: null, entryFee: null, sourceUrl: null, lastVerifiedOn: '2026-12-10',
  isSample: false,
  schedules: [{ kind: 'FINAL', label: '본선 발표', startDate: '2027-01-10', endDate: '2027-01-10', atTime: null, method: 'OFFLINE', methodText: null, place: '대전', memo: null }],
  links: [{ url: 'https://example.org/apply', kind: 'OFFICIAL_APPLY', primary: true, verifiedOn: null }],
}

function serve(status: number, body: unknown) {
  vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify(body), {
    status, headers: { 'Content-Type': status >= 400 ? 'application/problem+json' : 'application/json' },
  })))
}

afterEach(() => vi.unstubAllGlobals())

describe('공모전 상세', () => {
  it('상태, 마감 시각, 일정, 신청 링크를 보여 주고 모르는 값은 공지를 확인하라고 한다', async () => {
    serve(200, detail)
    render(<AppProviders router={createMemoryRouter(routes, { initialEntries: ['/contests/7'] })} />)

    expect(await screen.findByRole('heading', { level: 1, name: '전국 학생 발명 공모전' })).toBeInTheDocument()
    expect(screen.getByText('오늘 마감')).toBeInTheDocument()
    expect(screen.getByText(/12\.13 \(일\) 18:00/)).toBeInTheDocument()
    expect(screen.getByText('본선 발표')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '신청하러 가기' })).toHaveAttribute('href', 'https://example.org/apply')
    expect(screen.getAllByText('주최 측 공지를 확인하세요').length).toBeGreaterThan(0)
  })

  it('없는 공모전은 안내 화면', async () => {
    serve(404, { status: 404, detail: '공모전을 찾을 수 없습니다.' })
    render(<AppProviders router={createMemoryRouter(routes, { initialEntries: ['/contests/999'] })} />)

    expect(await screen.findByText('공모전을 찾을 수 없어요')).toBeInTheDocument()
  })
})
