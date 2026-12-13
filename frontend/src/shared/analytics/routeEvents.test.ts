import { describe, expect, it } from 'vitest'
import { outboundEvent, routeEvent } from './routeEvents'

const at = (pathname: string, search = '') => ({ pathname, search })

describe('routeEvent', () => {
  it('목록에 들어오면 목록 조회', () => {
    expect(routeEvent(undefined, at('/contests'))).toEqual({ type: 'LIST_VIEW', props: { kind: 'contests' } })
    expect(routeEvent(at('/'), at('/festivals/list'))).toEqual({ type: 'LIST_VIEW', props: { kind: 'festivals' } })
  })

  it('같은 목록에서 필터가 바뀌면 바뀐 필터 이름만 남긴다', () => {
    const hit = routeEvent(at('/contests', '?level=HIGH'), at('/contests', '?level=HIGH&q=비밀+검색어&sort=prize'))
    expect(hit).toEqual({ type: 'FILTER_APPLY', props: { kind: 'contests', filter: 'q,sort' } })
    expect(JSON.stringify(hit)).not.toContain('비밀')
  })

  it('필터가 그대로면 기록하지 않는다', () => {
    expect(routeEvent(at('/contests', '?level=HIGH'), at('/contests', '?level=HIGH'))).toBeUndefined()
  })

  it('상세는 어디서 왔는지와 함께', () => {
    expect(routeEvent(at('/contests'), at('/contests/12'))).toEqual({ type: 'DETAIL_VIEW', props: { kind: 'contests', from: 'list' } })
    expect(routeEvent(undefined, at('/festivals/7'))).toEqual({ type: 'DETAIL_VIEW', props: { kind: 'festivals', from: 'direct' } })
    expect(routeEvent(at('/me/bookmarks'), at('/festivals/7'))?.props.from).toBe('other')
  })

  it('그 밖의 화면은 기록하지 않는다', () => {
    expect(routeEvent(at('/'), at('/me'))).toBeUndefined()
    expect(routeEvent(at('/'), at('/contests/past'))).toBeUndefined()
    expect(routeEvent(at('/'), at('/login'))).toBeUndefined()
  })
})

describe('outboundEvent', () => {
  it('어느 종류의 상세에서 나갔는지만 남긴다', () => {
    expect(outboundEvent('/contests/3')).toEqual({ type: 'OUTBOUND_CLICK', props: { kind: 'contests' } })
    expect(outboundEvent('/me')).toEqual({ type: 'OUTBOUND_CLICK', props: { kind: 'other' } })
  })
})
