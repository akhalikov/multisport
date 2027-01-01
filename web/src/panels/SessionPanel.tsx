import type { Call, PlannedSession, Today, TodaySession, WeekSessions } from '../api'
import { LoadState } from '../components'
import { formatDayLong, formatDuration } from '../format'
import { KIND_TAG, SPORT, sportWord, stepLine } from '../sessions'
import type { Load } from '../useLoad'

const CALL_WORD: Record<Call, string> = {
  GO: 'Go',
  GO_EASY: 'Go easy',
  MOVE: 'Move it',
  NO_GO: 'No-go',
  NO_CALL: 'No call',
  OFF: 'Off',
}

export function SessionPanel({
  day,
  today,
  weekLoad,
  todayLoad,
  onBackToToday,
}: {
  day: string
  today: string
  weekLoad: Load<WeekSessions>
  todayLoad: Load<Today>
  onBackToToday: () => void
}) {
  const isToday = day === today
  const week = weekLoad.data
  const sessions = week?.sessions.filter((session) => session.date === day) ?? []
  const calls = isToday ? todayLoad.data?.sessions : undefined

  return (
    <section className="stack" aria-labelledby="session">
      <div className="section-head">
        <h2 id="session" className="section-title">
          {isToday ? "Today's session" : formatDayLong(day)}
        </h2>
        {!isToday && (
          <button className="button" onClick={onBackToToday}>
            Back to today
          </button>
        )}
      </div>
      <LoadState isLoading={weekLoad.isLoading && !week} error={weekLoad.error} onRetry={weekLoad.reload} />
      {week && week.sessions.length === 0 && <p>No plan for this week yet. The coach writes it.</p>}
      {week && week.sessions.length > 0 && sessions.length === 0 && <p>{isToday ? 'Nothing planned today.' : 'Nothing planned.'}</p>}
      {sessions.map((session, index) => (
        <SessionDetail key={index} session={session} call={calls?.[index]} />
      ))}
    </section>
  )
}

function SessionDetail({ session, call }: { session: PlannedSession; call: TodaySession | undefined }) {
  if (session.kind === 'REST') return <p className="session-title">Rest day.</p>
  const tag = KIND_TAG[session.kind]
  const facts = [sportWord(session), formatDuration(session.durationS)]
  if (session.runDistanceM !== null) facts.push(`run ${(session.runDistanceM / 1000).toLocaleString('en-GB')} km`)

  return (
    <article className="session-detail stack" style={{ borderLeftColor: (session.sport && SPORT[session.sport]?.color) ?? 'var(--hairline)' }}>
      <h3 className="session-title">
        {session.title ?? sportWord(session)}
        {tag && <span className="tag">{tag}</span>}
      </h3>
      <p className="muted">{facts.join(' · ')}</p>
      {call && <CallLine call={call} />}
      {session.steps.length > 0 && <Steps steps={session.steps} />}
      {session.description && <p>Coach: {session.description}</p>}
    </article>
  )
}

function CallLine({ call }: { call: TodaySession }) {
  const swap = call.swap
  const text: Record<Call, string> = {
    GO: 'Readiness agrees with the plan.',
    GO_EASY: swap ? `Readiness says easy. Swap it for: ${swap.title ?? sportWord(swap)}, ${formatDuration(swap.durationS)}, HR zone 2.` : 'Readiness says easy.',
    MOVE: 'Readiness says easy. A test on tired legs is worse than no test: move it to another day.',
    NO_GO: `Readiness says rest. ${swap?.title ?? 'Rest'}.`,
    NO_CALL: 'Not enough data. Go by feel.',
    OFF: 'Time off. The plan stays as the coach wrote it.',
  }
  return (
    <p className="call-line">
      <strong>{CALL_WORD[call.call]}</strong> {text[call.call]}
    </p>
  )
}

function Steps({ steps }: { steps: PlannedSession['steps'] }) {
  return (
    <ol className="steps">
      {steps.map((step, index) =>
        step.type === 'REPEAT' ? (
          <li key={index}>
            {step.count} ×
            <ol className="steps">
              {step.steps.map((repeatedStep, repeatedIndex) => (
                <li key={repeatedIndex}>{stepLine(repeatedStep)}</li>
              ))}
            </ol>
          </li>
        ) : (
          <li key={index}>{stepLine(step)}</li>
        ),
      )}
    </ol>
  )
}
