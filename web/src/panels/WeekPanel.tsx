import { api, type PlannedSession, type SessionKind, type Sport, type WeekSessions, type WeekType } from '../api'
import { LoadState, SportBar, SportLegend } from '../components'
import { addDays, formatDayShort, formatDuration, formatHours, formatWeekday, mondayOf } from '../format'
import { useLoad } from '../useLoad'

const WEEK_TYPE: Record<WeekType, string> = {
  LOAD: 'Load week',
  RECOVERY: 'Recovery week',
  TAPER: 'Taper week',
  RACE: 'Race week',
}

const SPORT: Partial<Record<Sport, { word: string; color: string }>> = {
  SWIMMING: { word: 'Swim', color: 'var(--swim)' },
  CYCLING: { word: 'Ride', color: 'var(--bike)' },
  RUNNING: { word: 'Run', color: 'var(--run)' },
  STRENGTH: { word: 'Strength', color: 'var(--strength)' },
  CLIMBING: { word: 'Climbing', color: 'var(--ink-2)' },
  WALKING_HIKING: { word: 'Walk', color: 'var(--ink-2)' },
}

const KIND_TAG: Partial<Record<SessionKind, string>> = {
  QUALITY_RIDE: 'quality',
  QUALITY_RUN: 'quality',
  SWIM_QUALITY: 'quality',
  LONG_RIDE: 'long',
  LONG_RUN: 'long',
  BRICK: 'brick',
  BENCHMARK: 'test',
  STRENGTH_LEGS: 'legs',
}

export function WeekPanel({ today }: { today: string }) {
  const monday = mondayOf(today)
  const { data: week, error, isLoading, reload } = useLoad(() => api.getWeekSessions(monday), [monday])

  return (
    <section className="stack" aria-labelledby="this-week">
      <h2 id="this-week" className="section-title">
        This week
      </h2>
      <LoadState isLoading={isLoading && !week} error={error} onRetry={reload} />
      {week && <WeekContent week={week} today={today} />}
    </section>
  )
}

function WeekContent({ week, today }: { week: WeekSessions; today: string }) {
  const days = [0, 1, 2, 3, 4, 5, 6].map((offset) => addDays(week.weekStart, offset))

  return (
    <>
      <p className="muted">
        {week.weekType && `${WEEK_TYPE[week.weekType]} · `}
        {formatHours(week.plannedHours.total)} planned
        {week.targetHours !== null && ` of ${formatHours(week.targetHours)}`}
      </p>
      {week.sessions.length === 0 && <p>No plan for this week yet. The coach writes it.</p>}
      <ol className="week-days">
        {days.map((day) => (
          <DayColumn
            key={day}
            day={day}
            isToday={day === today}
            isPast={day < today}
            sessions={week.sessions.filter((session) => session.date === day)}
          />
        ))}
      </ol>
      {week.sportHours && (
        <div className="stack">
          <SportLegend />
          <HoursRow label="Planned" week={week} hours={week.plannedHours} />
          <HoursRow label="Target" week={week} hours={week.sportHours} />
        </div>
      )}
      {week.findings.length > 0 && (
        <div className="status-line">
          {week.findings.map((finding) => (
            <p key={`${finding.rule}-${finding.date}`}>{finding.message}</p>
          ))}
        </div>
      )}
    </>
  )
}

function DayColumn({ day, isToday, isPast, sessions }: { day: string; isToday: boolean; isPast: boolean; sessions: PlannedSession[] }) {
  return (
    <li className={`week-day${isToday ? ' today' : ''}${isPast ? ' past' : ''}`} aria-label={`${formatWeekday(day)} ${formatDayShort(day)}`}>
      <p className="week-day-name">
        {formatWeekday(day)} <span className="muted small">{formatDayShort(day)}</span>
        {isToday && <span className="tag">Today</span>}
      </p>
      {sessions.length === 0 && <p className="muted small">Rest</p>}
      {sessions.map((session, index) => (
        <SessionBlock key={index} session={session} />
      ))}
    </li>
  )
}

function SessionBlock({ session }: { session: PlannedSession }) {
  if (session.kind === 'REST') return <p className="muted small">Rest</p>
  const sport = session.sport ? SPORT[session.sport] : undefined
  const tag = KIND_TAG[session.kind]
  return (
    <div className="session-block" style={{ borderLeftColor: sport?.color ?? 'var(--hairline)' }}>
      <p>
        <strong>{sport?.word ?? 'Session'}</strong> {formatDuration(session.durationS)}
        {tag && <span className="tag">{tag}</span>}
      </p>
      {session.title && <p className="small muted">{session.title}</p>}
    </div>
  )
}

function HoursRow({ label, week, hours }: { label: string; week: WeekSessions; hours: WeekSessions['plannedHours'] }) {
  const scaleHours = Math.max(week.plannedHours.total, week.sportHours?.total ?? 0, 1)
  return (
    <div className="hours-row">
      <span className="small">{label}</span>
      <SportBar sportHours={hours} scaleHours={scaleHours} />
      <span className="hours small">{formatHours(hours.total)}</span>
    </div>
  )
}
