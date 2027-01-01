// Shapes from ADR 0009 (the engine API) and ADR 0017 and 0018 (login and logout) and ADR 0019 (Garmin sync) and ADR 0020 (time off) and ADR 0021 (athlete and goals).

export type Verdict = 'GO' | 'EASY' | 'REST' | 'INSUFFICIENT_DATA' | 'TIME_OFF'

export type Call = 'GO' | 'GO_EASY' | 'MOVE' | 'NO_GO' | 'NO_CALL' | 'OFF'

export interface TodaySession {
  session: PlannedSession
  call: Call
  swap: PlannedSession | null
}

export interface Today {
  date: string
  verdict: Verdict
  acwr: number | null
  acuteTss: number | null
  chronicWeeklyTss: number | null
  tsb: number | null
  reasons: string[]
  sessions: TodaySession[]
}

export type WeekType = 'LOAD' | 'RECOVERY' | 'TAPER' | 'RACE'

export interface SportHours {
  swim: number
  bike: number
  run: number
  strength: number
  total: number
}

export interface SeasonWeek {
  index: number
  weekStart: string
  block: string
  blockLabel: string
  phase: string
  type: WeekType
  targetHours: number
  sportHours: SportHours
  focus: string
  events: string[]
}

export interface Finding {
  severity: 'ERROR' | 'WARNING'
  rule: string
  date: string | null
  message: string
}

export interface Goal {
  key: string
  name: string
  date: string
  dateIsExact: boolean
  priority: 'A' | 'B'
}

export interface Season {
  weeks: SeasonWeek[]
  assumptions: string[]
  findings: Finding[]
  goals: Goal[]
}

export interface FitnessDay {
  date: string
  tss: number
  ctl: number
  atl: number
  tsb: number
}

export interface IntensityWeek {
  weekStart: string
  totalHours: number
  lowShare: number
  moderateShare: number
  highShare: number
  verdict: 'ON_TARGET' | 'SLIGHTLY_HOT' | 'TOO_MUCH_INTENSITY' | 'GREY_ZONE' | 'NO_DATA'
  message: string
}

export interface Fitness {
  from: string
  to: string
  days: FitnessDay[]
  weeks: IntensityWeek[]
}

export type GateState = 'OPEN' | 'CANDIDATE' | 'PASSED'

export interface Gate {
  key: string
  title: string
  state: GateState
  evidence: string | null
  activityIds: string[]
  behindSchedule: boolean
  targetFrom: string
  targetTo: string
}

export interface Gates {
  gates: Gate[]
  goNoGo: {
    goalKey: string
    decideBy: string
    requiredGates: string[]
    decision: 'GO' | 'PENDING' | 'DEFER'
    missing: string[]
    message: string
  }
  condition: {
    until: string
    breaches: { weekStart: string; activityId: string | null; message: string }[]
  }
}

export interface GateConfirmation {
  gateKey: string
  confirmedOn: string
}

export type SessionKind =
  | 'REST'
  | 'EASY_RIDE'
  | 'QUALITY_RIDE'
  | 'LONG_RIDE'
  | 'EASY_RUN'
  | 'QUALITY_RUN'
  | 'LONG_RUN'
  | 'BRICK'
  | 'SWIM_TECHNIQUE'
  | 'SWIM_ENDURANCE'
  | 'SWIM_QUALITY'
  | 'STRENGTH_LEGS'
  | 'STRENGTH_UPPER'
  | 'CLIMBING'
  | 'WALK'
  | 'BENCHMARK'

export type Sport =
  | 'CYCLING'
  | 'RUNNING'
  | 'SWIMMING'
  | 'STRENGTH'
  | 'CLIMBING'
  | 'WALKING_HIKING'
  | 'MOBILITY'
  | 'WINTER_SPORTS'
  | 'SURFING'
  | 'OTHER'

export interface WorkoutStep {
  type: 'WARMUP' | 'INTERVAL' | 'RECOVERY' | 'REST' | 'COOLDOWN' | 'REPEAT'
  durationS: number | null
  distanceM: number | null
  target: { type: 'NONE' | 'HR_ZONE' | 'POWER_ZONE' | 'PACE_ZONE'; zone: number | null } | null
  count: number | null
  steps: WorkoutStep[]
  sport: Sport | null
  note: string | null
}

export interface PlannedSession {
  date: string
  kind: SessionKind
  sport: Sport | null
  hard: boolean
  durationS: number
  runDistanceM: number | null
  qualityRun: boolean
  title: string | null
  description: string | null
  steps: WorkoutStep[]
}

export interface WeekSessions {
  weekStart: string
  weekType: WeekType | null
  targetHours: number | null
  sportHours: SportHours | null
  plannedHours: SportHours
  sessions: PlannedSession[]
  findings: Finding[]
}

export interface GarminSync {
  enabled: boolean
  running: boolean
  lastSyncAt: string | null
  lastFailure: 'KEY_REFUSED' | 'TOO_MANY_REQUESTS' | 'GARMIN_UNAVAILABLE' | 'UNEXPECTED' | null
  lastSuccessAt: string | null
}

export type TimeOffType = 'SICKNESS' | 'INJURY' | 'TRAVEL' | 'FAMILY' | 'OTHER'

export interface NewTimeOff {
  type: TimeOffType
  firstDay: string
  lastDay: string | null
  note: string | null
}

export interface TimeOff extends NewTimeOff {
  id: number
  allowsTraining: boolean
}

export interface Athlete {
  name: string
  streak: { weeks: number; paused: boolean }
}

export class NotLoggedInError extends Error {}

export class ApiError extends Error {
  constructor(message: string, readonly status: number) {
    super(message)
  }
}

async function messageOf(response: Response): Promise<string | null> {
  try {
    const body = await response.json()
    return typeof body?.message === 'string' ? body.message : null
  } catch {
    return null
  }
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const response = await fetch(path, {
    ...init,
    credentials: 'same-origin',
    headers: { Accept: 'application/json', ...(init.body ? { 'Content-Type': 'application/json' } : {}) },
  })
  if (response.status === 401) {
    throw new NotLoggedInError((await messageOf(response)) ?? 'Not logged in.')
  }
  if (!response.ok) {
    throw new ApiError((await messageOf(response)) ?? `The server answered ${response.status}.`, response.status)
  }
  if (response.status === 204) return undefined as T
  return (await response.json()) as T
}

function query(params: Record<string, string | boolean | undefined>): string {
  const entries = Object.entries(params).filter((entry): entry is [string, string | boolean] => entry[1] !== undefined)
  return entries.length ? `?${new URLSearchParams(entries.map(([key, value]) => [key, String(value)]))}` : ''
}

export const api = {
  getAthlete: () => request<Athlete>('/api/athlete'),
  getToday: (legsSore?: boolean) => request<Today>(`/api/today${query({ legsSore })}`),
  getSeason: () => request<Season>('/api/season'),
  getFitness: (from?: string, to?: string) => request<Fitness>(`/api/fitness${query({ from, to })}`),
  getGates: () => request<Gates>('/api/gates'),
  getWeekSessions: (monday: string) => request<WeekSessions>(`/api/weeks/${monday}/sessions`),
  getGarminSync: () => request<GarminSync>('/api/garmin-sync'),
  createGarminSync: () => request<void>('/api/garmin-sync', { method: 'POST' }),
  getTimeOff: () => request<TimeOff[]>('/api/time-off'),
  createTimeOff: (period: NewTimeOff) => request<TimeOff>('/api/time-off', { method: 'POST', body: JSON.stringify(period) }),
  updateTimeOff: (id: number, period: NewTimeOff) =>
    request<TimeOff>(`/api/time-off/${id}`, { method: 'PUT', body: JSON.stringify(period) }),
  deleteTimeOff: (id: number) => request<void>(`/api/time-off/${id}`, { method: 'DELETE' }),
  createGateConfirmation: (gateKey: string) =>
    request<GateConfirmation>(`/api/gates/${encodeURIComponent(gateKey)}/confirmation`, { method: 'POST' }),
  deleteSession: () => request<void>('/api/session', { method: 'DELETE' }),
}
