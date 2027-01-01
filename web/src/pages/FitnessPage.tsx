import { useState } from 'react'
import { api, type TimeOff, type Today } from '../api'
import { LoadState } from '../components'
import { addDays } from '../format'
import { FitnessCharts, IntensityWeeks, RangeButtons } from '../panels/FitnessPanels'
import { LoadFigures } from '../panels/TodayPanel'
import { useLoad } from '../useLoad'

export function FitnessPage({
  today,
  readiness,
  timeOff,
  syncCount,
}: {
  today: string
  readiness: Today | null
  timeOff: TimeOff[]
  syncCount: number
}) {
  const [rangeDays, setRangeDays] = useState(91)
  const from = addDays(today, -rangeDays)
  const { data: fitness, error, isLoading, reload } = useLoad(() => api.getFitness(from, today), [from, today, syncCount])

  return (
    <div className="page">
      {readiness && <LoadFigures today={readiness} />}
      <section className="stack" aria-labelledby="charts">
        <div className="section-head">
          <h2 id="charts" className="section-title">
            Over time
          </h2>
          <RangeButtons rangeDays={rangeDays} onChange={setRangeDays} />
        </div>
        <LoadState isLoading={isLoading && !fitness} error={error} onRetry={reload} />
        {fitness && (
          <div style={{ opacity: isLoading ? 0.55 : 1 }}>
            <FitnessCharts fitness={fitness} timeOff={timeOff} />
          </div>
        )}
      </section>
      <section className="stack" aria-labelledby="intensity">
        <h2 id="intensity" className="section-title">
          Past weeks: easy and hard training
        </h2>
        {fitness && (
          <div style={{ opacity: isLoading ? 0.55 : 1 }}>
            <IntensityWeeks fitness={fitness} />
          </div>
        )}
      </section>
    </div>
  )
}
