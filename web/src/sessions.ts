import type { PlannedSession, SessionKind, Sport, WorkoutStep } from './api'
import { formatDuration } from './format'

export const SPORT: Partial<Record<Sport, { word: string; color: string }>> = {
  SWIMMING: { word: 'Swim', color: 'var(--swim)' },
  CYCLING: { word: 'Ride', color: 'var(--bike)' },
  RUNNING: { word: 'Run', color: 'var(--run)' },
  STRENGTH: { word: 'Strength', color: 'var(--strength)' },
  CLIMBING: { word: 'Climbing', color: 'var(--ink-2)' },
  WALKING_HIKING: { word: 'Walk', color: 'var(--ink-2)' },
}

export const KIND_TAG: Partial<Record<SessionKind, string>> = {
  QUALITY_RIDE: 'quality',
  QUALITY_RUN: 'quality',
  SWIM_QUALITY: 'quality',
  LONG_RIDE: 'long',
  LONG_RUN: 'long',
  BRICK: 'brick',
  BENCHMARK: 'test',
  STRENGTH_LEGS: 'legs',
}

export function sportWord(session: PlannedSession): string {
  return (session.sport && SPORT[session.sport]?.word) ?? 'Session'
}

const STEP_WORD: Record<WorkoutStep['type'], string> = {
  WARMUP: 'warm-up',
  INTERVAL: 'interval',
  RECOVERY: 'recovery',
  REST: 'rest',
  COOLDOWN: 'cool-down',
  REPEAT: 'repeat',
}

const TARGET_WORD = { HR_ZONE: 'HR zone', POWER_ZONE: 'power zone', PACE_ZONE: 'pace zone' } as const

export function stepLine(step: WorkoutStep): string {
  const length = step.durationS !== null ? formatDuration(step.durationS) : `${((step.distanceM ?? 0) / 1000).toLocaleString('en-GB')} km`
  const target = step.target && step.target.type !== 'NONE' ? ` · ${TARGET_WORD[step.target.type]} ${step.target.zone}` : ''
  const sport = step.sport === 'RUNNING' ? ' run' : ''
  const note = step.note ? ` · ${step.note}` : ''
  return `${length} ${STEP_WORD[step.type]}${sport}${target}${note}`
}
