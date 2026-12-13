import type { ContestStatus } from './contestPeriod'

/** 마감 3일 이내면 붉은색. 색은 보조이고 글자(D-2, 오늘 마감)가 늘 같이 있다. */
export function deadlineTone(status: ContestStatus, dDay: number): 'urgent' | 'calm' | 'muted' | 'normal' {
  if (status === 'CLOSED') return 'muted'
  if (status === 'UPCOMING') return 'calm'
  return dDay <= 3 ? 'urgent' : 'normal'
}
