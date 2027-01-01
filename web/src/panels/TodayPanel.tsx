import type { TimeOff, Today, Verdict } from '../api'
import { Blaze, LoadState } from '../components'
import { formatNumber } from '../format'
import { timeOffOn } from '../timeOff'
import type { Load } from '../useLoad'
import { CurrentTimeOff } from './TimeOffPanel'

const VERDICT_LINE: Record<Verdict, string> = {
  GO: 'Fine for quality if the plan says so.',
  EASY: 'Keep it easy today.',
  REST: 'Rest, or very easy movement only.',
  INSUFFICIENT_DATA: 'Not enough data for a call yet.',
  TIME_OFF: 'No training today.',
}

export function TodayPanel({
  todayLoad,
  legsSore,
  onLegsSore,
  timeOff,
  onAddTimeOff,
  onEditTimeOff,
  onTimeOffChanged,
}: {
  todayLoad: Load<Today>
  legsSore: boolean | undefined
  onLegsSore: (legsSore: boolean) => void
  timeOff: TimeOff[]
  onAddTimeOff: () => void
  onEditTimeOff: (period: TimeOff) => void
  onTimeOffChanged: () => void
}) {
  const { data: today, error, isLoading, reload } = todayLoad

  return (
    <section className="stack" aria-labelledby="today" aria-busy={isLoading}>
      <h2 id="today" className="section-title">
        Readiness
      </h2>
      {today && (
        <>
          <Blaze verdict={today.verdict} />
          <p>{VERDICT_LINE[today.verdict]}</p>

          {today.verdict === 'TIME_OFF' ? (
            timeOffOn(today.date, timeOff, today.date)
              .filter((period) => !period.allowsTraining)
              .map((period) => (
                <CurrentTimeOff
                  key={period.id}
                  period={period}
                  today={today.date}
                  onEdit={() => onEditTimeOff(period)}
                  onChanged={onTimeOffChanged}
                />
              ))
          ) : (
            <>
              <section className="panel stack" aria-labelledby="body-check">
                <h3 id="body-check">How do the legs feel?</h3>
                <p className="muted small">The device cannot see sore legs. Your answer wins over its numbers.</p>
                <div className="choice">
                  <button className="button" aria-pressed={legsSore === false} onClick={() => onLegsSore(false)}>
                    Fine
                  </button>
                  <button className="button" aria-pressed={legsSore === true} onClick={() => onLegsSore(true)}>
                    Sore
                  </button>
                </div>
              </section>
              <button className="button" onClick={onAddTimeOff}>
                Add time off
              </button>
            </>
          )}

          <details>
            <summary>Why</summary>
            <ul className="reasons">
              {today.reasons.map((reason) => (
                <li key={reason}>{reason}</li>
              ))}
            </ul>
          </details>
        </>
      )}
      <LoadState isLoading={isLoading && !today} error={error} onRetry={reload} />
    </section>
  )
}

export function LoadFigures({ today }: { today: Today }) {
  return (
    <section className="stack" aria-labelledby="load">
      <h2 id="load" className="section-title">
        Load
      </h2>
      <dl className="figures">
        <div>
          <dt>Last 7 days vs usual week</dt>
          <dd>{today.acwr === null ? 'Not yet' : `${formatNumber(today.acwr, 2)}×`}</dd>
        </div>
        <div>
          <dt>Form (TSB)</dt>
          <dd>{formatNumber(today.tsb, 0)}</dd>
        </div>
        <div>
          <dt>Last 7 days, TSS</dt>
          <dd>{formatNumber(today.acuteTss, 0)}</dd>
        </div>
        <div>
          <dt>Usual week, TSS</dt>
          <dd>{formatNumber(today.chronicWeeklyTss, 0)}</dd>
        </div>
      </dl>
    </section>
  )
}
