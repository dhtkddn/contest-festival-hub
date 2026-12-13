import { describe, expect, it } from 'vitest'
import { landingEvent, outboundEvent, routeEvent } from './routeEvents'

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

describe('landingEvent', () => {
  it('처음 들어오면 어디서 왔는지 남긴다. 표시가 없으면 none', () => {
    expect(landingEvent(undefined, at('/', '?utm_source=everytime&utm_medium=post'))).toEqual({
      type: 'LANDING', props: { source: 'everytime', medium: 'post' },
    })
    expect(landingEvent(undefined, at('/contests'))).toEqual({ type: 'LANDING', props: { source: 'none' } })
  })

  it('화면을 옮겨 다니는 동안에는 다시 남기지 않는다', () => {
    expect(landingEvent(at('/'), at('/contests'))).toBeUndefined()
    expect(landingEvent(at('/', '?utm_source=a'), at('/contests', '?utm_source=a'))).toBeUndefined()
  })

  it('앱에서 알림을 눌러 들어오면 새로 남긴다', () => {
    expect(landingEvent(at('/'), at('/contests/3', '?utm_source=notify&utm_medium=push'))).toEqual({
      type: 'LANDING', props: { source: 'notify', medium: 'push' },
    })
  })

  it('정해진 글자가 아니면 other로 남긴다(아무 글이나 쌓이지 않게)', () => {
    expect(landingEvent(undefined, at('/', '?utm_source=<script>'))?.props.source).toBe('other')
    expect(landingEvent(undefined, at('/', `?utm_source=${'a'.repeat(31)}`))?.props.source).toBe('other')
    expect(landingEvent(undefined, at('/', '?utm_source=Naver_Cafe-1'))?.props.source).toBe('naver_cafe-1')
  })
})

describe('들어온 곳 표시와 필터', () => {
  it('utm 값은 필터 변경으로 세지 않는다', () => {
    expect(routeEvent(at('/contests'), at('/contests', '?utm_source=a'))).toBeUndefined()
  })
})
