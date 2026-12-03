import { useState } from 'react'
import { api, type Season, type SeasonWeek, type WeekType } from '../api'
import { LoadState, SportBar, SportLegend, SPORTS } from '../components'
import { formatDayShort, formatHours } from '../format'
import { useLoad } from '../useLoad'

const WEEK_TYPE: Record<WeekType, string> = {
  LOAD: 'Load',
  RECOVERY: 'Recovery',
  TAPER: 'Taper',
  RACE: 'Race',
}

const WEEKS_SHOWN_FIRST = 12

export function SeasonPanel() {
  const { data: season, error, isLoading, reload } = useLoad(() => api.getSeason(), [])
  const [isShowingAll, setIsShowingAll] = useState(false)

  return (
    <section className="stack" aria-labelledby="season">
      <h2 id="season" className="section-title">
        Season
      </h2>
      <LoadState isLoading={isLoading && !season} error={error} onRetry={reload} />
      {season && <SeasonContent season={season} isShowingAll={isShowingAll} onShowAll={() => setIsShowingAll(true)} />}
    </section>
  )
}

function SeasonContent({
  season,
  isShowingAll,
  onShowAll,
}: {
  season: Season
  isShowingAll: boolean
  onShowAll: () => void
}) {
  const [thisWeek, ...nextWeeks] = season.weeks
  const scaleHours = Math.max(...season.weeks.map((week) => week.sportHours.total))
  const shownWeeks = isShowingAll ? nextWeeks : nextWeeks.slice(0, WEEKS_SHOWN_FIRST)

  return (
    <>
      {season.findings.length > 0 && (
        <div className="status-line" role="alert">
          {season.findings.map((finding) => (
            <p key={`${finding.rule}-${finding.date}`}>{finding.message}</p>
          ))}
        </div>
      )}
      {thisWeek && <ThisWeek week={thisWeek} scaleHours={scaleHours} />}
      <h3>Weeks ahead</h3>
      <SportLegend />
      <div>
        {shownWeeks.map((week) => (
          <WeekRow key={week.weekStart} week={week} scaleHours={scaleHours} />
        ))}
      </div>
      {!isShowingAll && nextWeeks.length > WEEKS_SHOWN_FIRST && (
        <button className="button" onClick={onShowAll}>
          Show all {nextWeeks.length} weeks
        </button>
      )}
      <details>
        <summary>Assumptions behind the plan</summary>
        <ul className="muted small">
          {season.assumptions.map((assumption) => (
            <li key={assumption}>{assumption}</li>
          ))}
        </ul>
      </details>
    </>
  )
}

function ThisWeek({ week, scaleHours }: { week: SeasonWeek; scaleHours: number }) {
  return (
    <div className="stack">
      <p className="muted small">
        Week {week.index} of the season, from {formatDayShort(week.weekStart)}
      </p>
      <h3>
        {week.blockLabel}
        <span className="tag">{WEEK_TYPE[week.type]}</span>
      </h3>
      <p>{week.focus}</p>
      <p className="hours">{formatHours(week.targetHours)} planned</p>
      <SportBar sportHours={week.sportHours} scaleHours={scaleHours} tall />
      <table>
        <tbody>
          {SPORTS.map((sport) => (
            <tr key={sport.key}>
              <td>{sport.label}</td>
              <td>{formatHours(week.sportHours[sport.key])}</td>
            </tr>
          ))}
        </tbody>
      </table>
      {week.events.length > 0 && (
        <ul>
          {week.events.map((event) => (
            <li key={event}>{event}</li>
          ))}
        </ul>
      )}
    </div>
  )
}

function WeekRow({ week, scaleHours }: { week: SeasonWeek; scaleHours: number }) {
  return (
    <div className="week-row">
      <span className="week-date">{formatDayShort(week.weekStart)}</span>
      <span>
        {week.blockLabel}
        {week.type !== 'LOAD' && <span className="tag">{WEEK_TYPE[week.type]}</span>}
      </span>
      <span className="hours">{formatHours(week.targetHours)}</span>
      <SportBar sportHours={week.sportHours} scaleHours={scaleHours} />
      {week.events.length > 0 && (
        <ul className="events">
          {week.events.map((event) => (
            <li key={event}>{event}</li>
          ))}
        </ul>
      )}
    </div>
  )
}
