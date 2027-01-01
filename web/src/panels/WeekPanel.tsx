import type { PlannedSession, TimeOff, WeekSessions, WeekType } from '../api'
import { LoadState, SportBar, SportLegend } from '../components'
import type { Load } from '../useLoad'
import { addDays, formatDayShort, formatDuration, formatHours, formatWeekday } from '../format'
import { KIND_TAG, SPORT, sportWord } from '../sessions'
import { TIME_OFF_WORD, timeOffOn } from '../timeOff'

const WEEK_TYPE: Record<WeekType, string> = {
  LOAD: 'Full week',
  RECOVERY: 'Easier week',
  TAPER: 'Lighter week',
  RACE: 'Race week',
}

export function WeekPanel({
  weekLoad,
  today,
  selectedDay,
  onSelectDay,
  timeOff,
}: {
  weekLoad: Load<WeekSessions>
  today: string
  selectedDay: string
  onSelectDay: (day: string) => void
  timeOff: TimeOff[]
}) {
  const week = weekLoad.data
  return (
    <section className="stack" aria-labelledby="this-week">
      <h2 id="this-week" className="section-title">
        This week
      </h2>
      <LoadState isLoading={weekLoad.isLoading && !week} error={weekLoad.error} onRetry={weekLoad.reload} />
      {week && <WeekContent week={week} today={today} selectedDay={selectedDay} onSelectDay={onSelectDay} timeOff={timeOff} />}
    </section>
  )
}

function WeekContent({
  week,
  today,
  selectedDay,
  onSelectDay,
  timeOff,
}: {
  week: WeekSessions
  today: string
  selectedDay: string
  onSelectDay: (day: string) => void
  timeOff: TimeOff[]
}) {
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
            isSelected={day === selectedDay}
            onSelect={() => onSelectDay(day)}
            sessions={week.sessions.filter((session) => session.date === day)}
            timeOff={timeOffOn(day, timeOff, today)}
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

function DayColumn({
  day,
  isToday,
  isPast,
  isSelected,
  onSelect,
  sessions,
  timeOff,
}: {
  day: string
  isToday: boolean
  isPast: boolean
  isSelected: boolean
  onSelect: () => void
  sessions: PlannedSession[]
  timeOff: TimeOff[]
}) {
  return (
    <li className={`week-day${isToday ? ' today' : ''}${isPast ? ' past' : ''}${timeOff.length > 0 ? ' time-off' : ''}`} aria-label={`${formatWeekday(day)} ${formatDayShort(day)}`}>
      <button className="week-day-button" aria-pressed={isSelected} onClick={onSelect}>
        <span className="week-day-name">
          {formatWeekday(day)} <span className="muted small">{formatDayShort(day)}</span>
          {isToday && <span className="tag">Today</span>}
          {timeOff.map((period) => (
            <span key={period.id} className="tag">
              {TIME_OFF_WORD[period.type]}
            </span>
          ))}
        </span>
        {sessions.length === 0 && <span className="muted small">Rest</span>}
        {sessions.map((session, index) => (
          <SessionBlock key={index} session={session} />
        ))}
      </button>
    </li>
  )
}

function SessionBlock({ session }: { session: PlannedSession }) {
  if (session.kind === 'REST') return <span className="muted small">Rest</span>
  const tag = KIND_TAG[session.kind]
  return (
    <span className="session-block" style={{ borderLeftColor: (session.sport && SPORT[session.sport]?.color) ?? 'var(--hairline)' }}>
      <span>
        <strong>{sportWord(session)}</strong> {formatDuration(session.durationS)}{' '}
        {tag && <span className="tag">{tag}</span>}
      </span>
      {session.title && <span className="small muted">{session.title}</span>}
    </span>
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
