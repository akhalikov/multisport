import { api, type Goal } from '../api'
import { LoadState } from '../components'
import { formatCountdown, formatDayLong, parseDate } from '../format'
import { GatesPanel } from '../panels/GatesPanel'
import { useLoad } from '../useLoad'

export function GoalsPage({ today, syncCount }: { today: string; syncCount: number }) {
  const { data: season, error, isLoading, reload } = useLoad(() => api.getSeason(), [])

  return (
    <div className="page">
      <LoadState isLoading={isLoading && !season} error={error} onRetry={reload} />
      {season && (
        <ol className="goals">
          {season.goals
            .filter((goal) => goal.date >= today)
            .map((goal) => (
              <GoalCountdown key={goal.key} goal={goal} today={today} />
            ))}
        </ol>
      )}
      <GatesPanel syncCount={syncCount} />
    </div>
  )
}

function GoalCountdown({ goal, today }: { goal: Goal; today: string }) {
  const month = parseDate(goal.date).toLocaleDateString('en-GB', { month: 'long', year: 'numeric' })
  return (
    <li>
      <h2 className="section-title">{goal.name}</h2>
      <p className="countdown">
        {!goal.dateIsExact && 'about '}
        {formatCountdown(today, goal.date)}
      </p>
      <p className="muted">{goal.dateIsExact ? `${formatDayLong(goal.date)} ${goal.date.slice(0, 4)}` : `${month}, race not chosen yet`}</p>
    </li>
  )
}
