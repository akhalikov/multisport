import type { Fitness, IntensityWeek, TimeOff } from '../api'
import { formatDayShort, formatHours, formatNumber, formatPercent } from '../format'
import { LineChart } from '../LineChart'

export const RANGES = [
  { label: '6 weeks', days: 42 },
  { label: '3 months', days: 91 },
  { label: '6 months', days: 182 },
  { label: '1 year', days: 365 },
]

const ZONES: { key: keyof Pick<IntensityWeek, 'lowShare' | 'moderateShare' | 'highShare'>; label: string; color: string }[] = [
  { key: 'lowShare', label: 'Easy (Z1–Z2)', color: 'var(--zone-low)' },
  { key: 'moderateShare', label: 'Grey zone (Z3)', color: 'var(--zone-moderate)' },
  { key: 'highShare', label: 'Hard (Z4–Z5)', color: 'var(--zone-high)' },
]

export function RangeButtons({ rangeDays, onChange }: { rangeDays: number; onChange: (days: number) => void }) {
  return (
    <div className="ranges" role="group" aria-label="Time range">
      {RANGES.map((range) => (
        <button key={range.days} className="button" aria-pressed={range.days === rangeDays} onClick={() => onChange(range.days)}>
          {range.label}
        </button>
      ))}
    </div>
  )
}

export function FitnessCharts({ fitness, timeOff }: { fitness: Fitness; timeOff: TimeOff[] }) {
  const dates = fitness.days.map((day) => day.date)
  return (
    <div className="stack">
      <div>
        <h3>Fitness and fatigue</h3>
        <p className="muted small">Fitness (CTL) is your 42-day load, fatigue (ATL) your 7-day load. Both in TSS per day.</p>
        <LineChart
          title="Fitness and fatigue, TSS per day"
          dates={dates}
          series={[
            { label: 'Fitness', color: 'var(--ctl)', values: fitness.days.map((day) => day.ctl) },
            { label: 'Fatigue', color: 'var(--atl)', values: fitness.days.map((day) => day.atl) },
          ]}
          timeOff={timeOff}
        />
        <ul className="legend">
          <li>
            <span className="key line" style={{ background: 'var(--ctl)' }} />
            Fitness (CTL)
          </li>
          <li>
            <span className="key line" style={{ background: 'var(--atl)' }} />
            Fatigue (ATL)
          </li>
        </ul>
      </div>
      <div>
        <h3>Form</h3>
        <p className="muted small">Fitness minus fatigue. Below zero you are carrying fatigue; around +10 you are fresh.</p>
        <LineChart
          title="Form (TSB)"
          dates={dates}
          series={[{ label: 'Form', color: 'var(--ink)', values: fitness.days.map((day) => day.tsb) }]}
          showZero
          timeOff={timeOff}
        />
      </div>
      <details>
        <summary>Show the daily numbers as a table</summary>
        <table>
          <thead>
            <tr>
              <th>Day</th>
              <th>TSS</th>
              <th>Fitness</th>
              <th>Fatigue</th>
              <th>Form</th>
            </tr>
          </thead>
          <tbody>
            {[...fitness.days].reverse().map((day) => (
              <tr key={day.date}>
                <td>{formatDayShort(day.date)}</td>
                <td>{formatNumber(day.tss, 0)}</td>
                <td>{formatNumber(day.ctl, 1)}</td>
                <td>{formatNumber(day.atl, 1)}</td>
                <td>{formatNumber(day.tsb, 1)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </details>
    </div>
  )
}

export function IntensityWeeks({ fitness }: { fitness: Fitness }) {
  return (
    <div className="stack">
      <p className="muted small">Time in heart-rate zones. The aim is about 80% easy and little in the grey zone.</p>
      <ul className="legend">
        {ZONES.map((zone) => (
          <li key={zone.key}>
            <span className="key" style={{ background: zone.color }} />
            {zone.label}
          </li>
        ))}
      </ul>
      {fitness.weeks.length === 0 && <p className="muted">No heart-rate zone data in this range.</p>}
      <div>
        {[...fitness.weeks].reverse().map((week) => (
          <IntensityRow key={week.weekStart} week={week} />
        ))}
      </div>
    </div>
  )
}

function IntensityRow({ week }: { week: IntensityWeek }) {
  const description = ZONES.map((zone) => `${zone.label} ${formatPercent(week[zone.key])}`).join(', ')
  return (
    <div className="week-row">
      <span className="week-date">{formatDayShort(week.weekStart)}</span>
      <span className="small">{week.message}</span>
      <span className="hours">{formatHours(week.totalHours)}</span>
      <div className="bar" role="img" aria-label={description} title={description}>
        {ZONES.filter((zone) => week[zone.key] > 0).map((zone) => (
          <span key={zone.key} style={{ width: `${week[zone.key] * 100}%`, background: zone.color }} />
        ))}
      </div>
    </div>
  )
}
