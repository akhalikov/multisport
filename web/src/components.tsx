import type { SportHours, Verdict } from './api'
import { formatHours } from './format'

const BLAZE_CLASS: Record<Verdict, string> = {
  GO: 'go',
  EASY: 'easy',
  REST: 'rest',
  INSUFFICIENT_DATA: 'no-data',
}

const VERDICT_WORD: Record<Verdict, string> = {
  GO: 'Go',
  EASY: 'Easy',
  REST: 'Rest',
  INSUFFICIENT_DATA: 'No call yet',
}

// A Polish trail blaze: white, colour, white. The word on it carries the meaning, not the colour.
export function Blaze({ verdict, size = 'large' }: { verdict: Verdict; size?: 'large' | 'small' }) {
  return (
    <div className={`blaze ${BLAZE_CLASS[verdict]}${size === 'small' ? ' small' : ''}`}>
      <span className="blaze-band" />
      <span className="blaze-mark">{size === 'large' && <strong>{VERDICT_WORD[verdict]}</strong>}</span>
      <span className="blaze-band" />
    </div>
  )
}

export const SPORTS: { key: keyof Omit<SportHours, 'total'>; label: string; color: string }[] = [
  { key: 'swim', label: 'Swim', color: 'var(--swim)' },
  { key: 'bike', label: 'Bike', color: 'var(--bike)' },
  { key: 'run', label: 'Run', color: 'var(--run)' },
  { key: 'strength', label: 'Strength', color: 'var(--strength)' },
]

export function SportBar({ sportHours, scaleHours, tall = false }: { sportHours: SportHours; scaleHours: number; tall?: boolean }) {
  const description = SPORTS.map((sport) => `${sport.label} ${formatHours(sportHours[sport.key])}`).join(', ')
  return (
    <div className={`bar${tall ? ' tall' : ''}`} role="img" aria-label={description} title={description}>
      {SPORTS.filter((sport) => sportHours[sport.key] > 0).map((sport) => (
        <span key={sport.key} style={{ width: `${(sportHours[sport.key] / scaleHours) * 100}%`, background: sport.color }} />
      ))}
    </div>
  )
}

export function SportLegend() {
  return (
    <ul className="legend">
      {SPORTS.map((sport) => (
        <li key={sport.key}>
          <span className="key" style={{ background: sport.color }} />
          {sport.label}
        </li>
      ))}
    </ul>
  )
}

export function LoadState({ isLoading, error, onRetry }: { isLoading: boolean; error: string | null; onRetry: () => void }) {
  if (error) {
    return (
      <div className="status-line" role="alert">
        <p>{error}</p>
        <button className="button" onClick={onRetry}>
          Try again
        </button>
      </div>
    )
  }
  return isLoading ? <p className="muted">Loading…</p> : null
}
