import { useState } from 'react'
import { api, type Verdict } from '../api'
import { Blaze, LoadState } from '../components'
import { formatNumber } from '../format'
import { useLoad } from '../useLoad'

const VERDICT_LINE: Record<Verdict, string> = {
  GO: 'Fine for quality if the plan says so.',
  EASY: 'Keep it easy today.',
  REST: 'Rest, or very easy movement only.',
  INSUFFICIENT_DATA: 'Not enough data for a call yet.',
}

export function TodayPanel() {
  const [legsSore, setLegsSore] = useState<boolean | undefined>(undefined)
  const { data: today, error, isLoading, reload } = useLoad(() => api.getToday(legsSore), [legsSore])

  return (
    <section className="stack" aria-labelledby="today" aria-busy={isLoading}>
      <h2 id="today" className="section-title">
        Today
      </h2>
      {today && (
        <>
          <Blaze verdict={today.verdict} />
          <p>{VERDICT_LINE[today.verdict]}</p>

          <section className="panel stack" aria-labelledby="body-check">
            <h3 id="body-check">How do the legs feel?</h3>
            <p className="muted small">The device cannot see sore legs. Your answer wins over its numbers.</p>
            <div className="choice">
              <button className="button" aria-pressed={legsSore === false} onClick={() => setLegsSore(false)}>
                Fine
              </button>
              <button className="button" aria-pressed={legsSore === true} onClick={() => setLegsSore(true)}>
                Sore
              </button>
            </div>
          </section>

          <section aria-labelledby="why">
            <h3 id="why">Why</h3>
            <ul className="reasons">
              {today.reasons.map((reason) => (
                <li key={reason}>{reason}</li>
              ))}
            </ul>
          </section>

          <section aria-labelledby="load">
            <h3 id="load">Load</h3>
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
        </>
      )}
      <LoadState isLoading={isLoading && !today} error={error} onRetry={reload} />
    </section>
  )
}
