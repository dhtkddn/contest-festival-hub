import type { Schemas } from '../../shared/api/client'

/** 목록 필터. 주소(URL)에 그대로 담아 공유·뒤로 가기·새로고침 후에도 유지한다(CT-05). */
export type SchoolLevel = Schemas['ContestSummary']['targets'][number]
export type ParticipationType = Schemas['ContestSummary']['participation'][number]
export type HostType = Schemas['ContestSummary']['hostTypes'][number]
export type ProgressMode = NonNullable<Schemas['ContestSummary']['progressMode']>
export type ContestSort = 'deadline' | 'latest' | 'prize'
/** 보기 방식(CT-13). 달력은 같은 필터로 그 달에 마감하는 공모전을 보여 준다. */
export type ContestView = 'list' | 'calendar'

export interface ContestFilters {
  level: SchoolLevel[]
  category: number[]
  participation: ParticipationType[]
  mode: ProgressMode[]
  hostType: HostType[]
  noRegionLimit: boolean
  age: number | null
  q: string
  sort: ContestSort
  view: ContestView
  /** 달력 보기의 달(2027-01). null이면 이번 달 */
  month: string | null
}

export const SCHOOL_LEVELS: readonly SchoolLevel[] = ['ELEMENTARY', 'MIDDLE', 'HIGH', 'UNIVERSITY', 'GENERAL']
export const PARTICIPATION_TYPES: readonly ParticipationType[] = ['INDIVIDUAL', 'TEAM', 'ORGANIZATION']
export const PROGRESS_MODES: readonly ProgressMode[] = ['ONLINE', 'OFFLINE', 'HYBRID', 'SUBMISSION']
export const HOST_TYPES: readonly HostType[] = ['GOV', 'PUBLIC', 'COMPANY', 'UNIVERSITY', 'NONPROFIT']
const SORTS: readonly ContestSort[] = ['deadline', 'latest', 'prize']

export const EMPTY_FILTERS: ContestFilters = {
  level: [],
  category: [],
  participation: [],
  mode: [],
  hostType: [],
  noRegionLimit: false,
  age: null,
  q: '',
  sort: 'deadline',
  view: 'list',
  month: null,
}

/** 주소의 값 중 모르는 것은 버린다(잘못 붙여 넣은 주소로 400을 보지 않도록). */
export function parseFilters(params: URLSearchParams): ContestFilters {
  const pick = <T extends string>(key: string, allowed: readonly T[]) =>
    unique(params.getAll(key).filter((v): v is T => (allowed as readonly string[]).includes(v)))
  const age = Number.parseInt(params.get('age') ?? '', 10)
  const sort = params.get('sort')
  const view: ContestView = params.get('view') === 'calendar' ? 'calendar' : 'list'
  return {
    level: pick('level', SCHOOL_LEVELS),
    category: unique(params.getAll('category').map(Number).filter((n) => Number.isInteger(n) && n > 0)),
    participation: pick('participation', PARTICIPATION_TYPES),
    mode: pick('mode', PROGRESS_MODES),
    hostType: pick('hostType', HOST_TYPES),
    noRegionLimit: params.get('noRegionLimit') === 'true',
    age: Number.isInteger(age) && age >= 0 && age <= 150 ? age : null,
    q: (params.get('q') ?? '').trim(),
    sort: (SORTS as readonly string[]).includes(sort ?? '') ? (sort as ContestSort) : 'deadline',
    view,
    month: view === 'calendar' && /^\d{4}-(0[1-9]|1[0-2])$/.test(params.get('month') ?? '') ? params.get('month') : null,
  }
}

/** 기본값은 주소에 쓰지 않는다. 같은 필터면 항상 같은 주소가 나온다. */
export function toSearchParams(f: ContestFilters): URLSearchParams {
  const p = new URLSearchParams()
  f.level.forEach((v) => p.append('level', v))
  f.category.forEach((v) => p.append('category', String(v)))
  f.participation.forEach((v) => p.append('participation', v))
  f.mode.forEach((v) => p.append('mode', v))
  f.hostType.forEach((v) => p.append('hostType', v))
  if (f.noRegionLimit) p.set('noRegionLimit', 'true')
  if (f.age != null) p.set('age', String(f.age))
  if (f.q) p.set('q', f.q)
  if (f.sort !== 'deadline') p.set('sort', f.sort)
  if (f.view === 'calendar') {
    p.set('view', 'calendar')
    if (f.month) p.set('month', f.month)
  }
  return p
}

/** 정렬과 검색어를 뺀 필터 개수(필터 버튼의 숫자). */
export function activeFilterCount(f: ContestFilters): number {
  return (
    f.level.length +
    f.category.length +
    f.participation.length +
    f.mode.length +
    f.hostType.length +
    (f.noRegionLimit ? 1 : 0) +
    (f.age != null ? 1 : 0)
  )
}

function unique<T>(values: T[]): T[] {
  return [...new Set(values)]
}
