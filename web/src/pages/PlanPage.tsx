import { useState } from 'react'
import { api, type Gate, type Goal, type Season, type SeasonWeek, type TimeOff, type WeekType } from '../api'
import { LoadState, SportBar, SPORTS } from '../components'
import { addDays, formatCountdown, formatDayLong, formatDayRange, formatDayShort, formatHours, formatMonthRange } from '../format'
import { isJustBack, TIME_OFF_WORD, timeOffOn } from '../timeOff'
import { useLoad } from '../useLoad'

const WEEKS_SHOWN_FIRST = 5

const PHASE_LINE: Record<string, string> = {
  A1_BASE: 'Build the habit and learn the technique.',
  A2_WINTER_BUILD: 'Get stronger on the bike, mostly indoors. This is where the Tatra time is won.',
  A3_OUTDOOR_BUILD: 'Longer rides outside. The weeks get a little longer too.',
  A4_SPECIFIC: 'Practise the real thing: long climbs at the power you want to hold on the day.',
  A5_TAPER: 'Train less, so you arrive fresh.',
  BRIDGE: 'Recover, then race a short triathlon.',
  B1_TRI_BASE: 'Run and swim more. The bike holds its level.',
  B2_TRI_BUILD: 'Harder training in all three sports.',
  B3_TRI_SPECIFIC: 'Practise the full race, one piece after another.',
  B4_TAPER: 'Train less, so you arrive fresh.',
}

const WEEK_TYPE: Record<WeekType, { name: string; line: string }> = {
  LOAD: { name: 'Full week', line: 'Normal training hours.' },
  RECOVERY: { name: 'Easier week', line: 'Less training, so your body catches up.' },
  TAPER: { name: 'Lighter week', line: 'Less training before the big day.' },
  RACE: { name: 'Race week', line: 'Short and light before the race.' },
}

interface Phase {
  key: string
  label: string
  from: string
  to: string
  weeks: SeasonWeek[]
}

function phasesOf(weeks: SeasonWeek[]): Phase[] {
  const phases: Phase[] = []
  for (const week of weeks) {
    const lastPhase = phases.at(-1)
    const to = addDays(week.weekStart, 6)
    if (lastPhase?.key === week.block) {
      lastPhase.weeks.push(week)
      lastPhase.to = to
    } else {
      phases.push({ key: week.block, label: week.blockLabel, from: week.weekStart, to, weeks: [week] })
    }
  }
  return phases
}

export function PlanPage({ today, timeOff, syncCount }: { today: string; timeOff: TimeOff[]; syncCount: number }) {
  const { data: season, error, isLoading, reload } = useLoad(() => api.getSeason(), [today])
  const { data: gates } = useLoad(() => api.getGates(), [syncCount])

  return (
    <div className="page">
      <LoadState isLoading={isLoading && !season} error={error} onRetry={reload} />
      {season && <PlanContent season={season} gates={gates?.gates ?? []} today={today} timeOff={timeOff} />}
    </div>
  )
}

function PlanContent({ season, gates, today, timeOff }: { season: Season; gates: Gate[]; today: string; timeOff: TimeOff[] }) {
  const [isShowingAll, setIsShowingAll] = useState(false)
  const goal = season.goals.find(({ priority, date }) => priority === 'A' && date >= today)
  const currentTimeOff = timeOffOn(today, timeOff, today).find((period) => !period.allowsTraining)
  const isOldPlan = currentTimeOff !== undefined || isJustBack(timeOff, today)
  const scaleHours = Math.max(...season.weeks.map((week) => week.sportHours.total))
  const weekRows = { goals: season.goals, today, scaleHours, isOldPlan }

  return (
    <>
      {season.findings.length > 0 && (
        <div className="status-line" role="alert">
          {season.findings.map((finding) => (
            <p key={`${finding.rule}-${finding.date}`}>{finding.message}</p>
          ))}
        </div>
      )}
      {goal && <Road goal={goal} phases={phasesOf(season.weeks)} gates={gates} today={today} />}

      <section className="stack" aria-labelledby="next-weeks">
        <h2 id="next-weeks" className="section-title">
          This week and the next four
        </h2>
        {isOldPlan ? (
          <div className="panel" role="note">
            <h3>
              {currentTimeOff
                ? `You are on time off: ${TIME_OFF_WORD[currentTimeOff.type].toLowerCase()}, since ${formatDayShort(currentTimeOff.firstDay)}`
                : 'You are just back from time off'}
            </h3>
            <p>
              These hours do not change because of your time off. Do not use them as advice. The <a href="#today">Today page</a> tells
              you what to do each day, also when you come back.
            </p>
          </div>
        ) : (
          <p className="muted">
            How much training each week should hold. After three full weeks comes an easier one. The <a href="#today">Today page</a>{' '}
            decides each day.
          </p>
        )}
        <WeekRows weeks={season.weeks.slice(0, WEEKS_SHOWN_FIRST)} {...weekRows} />
        {!isShowingAll && season.weeks.length > WEEKS_SHOWN_FIRST && (
          <button className="button" onClick={() => setIsShowingAll(true)}>
            Show all weeks
          </button>
        )}
      </section>

      {isShowingAll &&
        phasesOf(season.weeks.slice(WEEKS_SHOWN_FIRST)).map((phase) => (
          <section key={phase.key} className="stack" aria-label={phase.label}>
            <h2 className="section-title">{phase.label}</h2>
            <p className="muted">{PHASE_LINE[phase.key]}</p>
            <WeekRows weeks={phase.weeks} {...weekRows} />
          </section>
        ))}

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

function Road({ goal, phases, gates, today }: { goal: Goal; phases: Phase[]; gates: Gate[]; today: string }) {
  const openGates = gates.filter((gate) => gate.state !== 'PASSED')
  const phasesToGoal = phases.filter((phase) => phase.from <= goal.date).map((phase) => ({ ...phase, to: phase.to < goal.date ? phase.to : goal.date }))

  return (
    <section aria-labelledby="road">
      <h2 id="road" className="plan-title">
        {goal.date === today ? `Today: ${goal.name}` : `${formatCountdown(today, goal.date)} to the ${goal.name}`}
      </h2>
      <p>
        {goal.dateIsExact ? `${formatDayLong(goal.date)} ${goal.date.slice(0, 4)}.` : 'The race is not chosen yet, so the date can move.'} You are
        in the {phasesToGoal[0]?.label} phase now.
      </p>
      <ol className="road">
        {phasesToGoal.map((phase, index) => {
          const isNow = index === 0
          const phaseGates = openGates.filter(({ targetFrom }) => `${targetFrom}-01` <= phase.to && (isNow || `${targetFrom}-01` >= phase.from))
          return (
            <li key={phase.key} aria-current={isNow ? 'step' : undefined}>
              <h3>{phase.label}</h3>
              <p className="muted small">{isNow ? `Now, until ${formatDayShort(phase.to)}` : formatDayRange(phase.from, phase.to)}</p>
              <p>{PHASE_LINE[phase.key]}</p>
              {phaseGates.map((gate) => (
                <p key={gate.key} className="small">
                  <strong>Checkpoint, {formatMonthRange(gate.targetFrom, gate.targetTo)}:</strong> {gate.title}
                </p>
              ))}
              {index === phasesToGoal.length - 1 && goal.dateIsExact && (
                <p className="small">
                  <strong>{formatDayShort(goal.date)}:</strong> {goal.name}
                </p>
              )}
            </li>
          )
        })}
      </ol>
    </section>
  )
}

function WeekRows({
  weeks,
  goals,
  today,
  scaleHours,
  isOldPlan,
}: {
  weeks: SeasonWeek[]
  goals: Goal[]
  today: string
  scaleHours: number
  isOldPlan: boolean
}) {
  return (
    <ol className={`plan-weeks${isOldPlan ? ' old-plan' : ''}`}>
      {weeks.map((week) => {
        const weekEnd = addDays(week.weekStart, 6)
        const isThisWeek = week.weekStart <= today && today <= weekEnd
        const race = goals.find((goal) => goal.date >= week.weekStart && goal.date <= weekEnd)
        return (
          <li key={week.weekStart}>
            <span className="week-date">{isThisWeek ? 'This week' : formatDayRange(week.weekStart, weekEnd)}</span>
            <div>
              <strong>{race ? `${WEEK_TYPE[week.type].name}: ${race.name}` : WEEK_TYPE[week.type].name}</strong>
              <p className="muted small">{WEEK_TYPE[week.type].line}</p>
            </div>
            <div>
              <SportBar sportHours={week.sportHours} scaleHours={scaleHours} />
              <ul className="legend">
                {SPORTS.filter((sport) => week.sportHours[sport.key] > 0).map((sport) => (
                  <li key={sport.key}>
                    <span className="key" style={{ background: sport.color }} />
                    {sport.label} {formatHours(week.sportHours[sport.key])}
                  </li>
                ))}
              </ul>
            </div>
            <div className="plan-hours">
              <span className="hours">{formatHours(week.sportHours.total)}</span>
              {isOldPlan && <p className="muted small">old plan</p>}
            </div>
          </li>
        )
      })}
    </ol>
  )
}
