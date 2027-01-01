import { useCallback, useState } from 'react'
import { api, type TimeOff } from './api'
import { LoadState } from './components'
import { addDays, formatDayLong, mondayOf, toIsoDate } from './format'
import { GarminSyncStatus } from './GarminSyncStatus'
import { LoginScreen } from './LoginScreen'
import { LogoutButton } from './LogoutButton'
import { TimeOffForm } from './TimeOffForm'
import { FitnessCharts, IntensityWeeks, RangeButtons } from './panels/FitnessPanels'
import { GatesPanel } from './panels/GatesPanel'
import { SeasonPanel } from './panels/SeasonPanel'
import { SessionPanel } from './panels/SessionPanel'
import { TimeOffPanel } from './panels/TimeOffPanel'
import { LoadFigures, TodayPanel } from './panels/TodayPanel'
import { WeekPanel } from './panels/WeekPanel'
import { ThemeButton } from './ThemeButton'
import { NotLoggedInContext, useLoad } from './useLoad'

export function App() {
  const [isLoggedOut, setIsLoggedOut] = useState(false)

  if (isLoggedOut) return <LoginScreen />

  return (
    <NotLoggedInContext.Provider value={() => setIsLoggedOut(true)}>
      <Dashboard />
    </NotLoggedInContext.Provider>
  )
}

function Dashboard() {
  const [rangeDays, setRangeDays] = useState(91)
  const [legsSore, setLegsSore] = useState<boolean | undefined>(undefined)
  const today = toIsoDate(new Date())
  const [selectedDay, setSelectedDay] = useState(today)
  const [syncCount, setSyncCount] = useState(0)
  const onSynced = useCallback(() => setSyncCount((count) => count + 1), [])
  const from = addDays(today, -rangeDays)
  const todayLoad = useLoad(() => api.getToday(legsSore), [legsSore, syncCount])
  const weekLoad = useLoad(() => api.getWeekSessions(mondayOf(today)), [today, syncCount])
  const fitnessLoad = useLoad(() => api.getFitness(from, today), [from, today, syncCount])
  const timeOffLoad = useLoad(() => api.getTimeOff(), [])
  const [timeOffForm, setTimeOffForm] = useState<{ period: TimeOff | null } | null>(null)
  const timeOff = timeOffLoad.data ?? []
  const fitness = fitnessLoad.data

  function onTimeOffChanged() {
    setTimeOffForm(null)
    timeOffLoad.reload()
    todayLoad.reload()
  }

  return (
    <div className="dashboard">
      <header className="dashboard-header">
        <h1>Multisport</h1>
        <div className="header-side">
          <GarminSyncStatus onSynced={onSynced} />
          <p className="muted">{formatDayLong(today)}</p>
          <ThemeButton />
          <LogoutButton />
        </div>
      </header>

      <div className="area-today">
        <TodayPanel
          todayLoad={todayLoad}
          legsSore={legsSore}
          onLegsSore={setLegsSore}
          timeOff={timeOff}
          onAddTimeOff={() => setTimeOffForm({ period: null })}
          onEditTimeOff={(period) => setTimeOffForm({ period })}
          onTimeOffChanged={onTimeOffChanged}
        />
      </div>

      <div className="area-session">
        <SessionPanel
          day={selectedDay}
          today={today}
          weekLoad={weekLoad}
          todayLoad={todayLoad}
          onBackToToday={() => setSelectedDay(today)}
        />
      </div>

      <div className="area-week">
        <WeekPanel weekLoad={weekLoad} today={today} selectedDay={selectedDay} onSelectDay={setSelectedDay} timeOff={timeOff} />
      </div>

      <section className="area-fitness stack" aria-labelledby="fitness">
        <div className="section-head">
          <h2 id="fitness" className="section-title">
            Fitness
          </h2>
          <RangeButtons rangeDays={rangeDays} onChange={setRangeDays} />
        </div>
        {todayLoad.data && <LoadFigures today={todayLoad.data} />}
        <LoadState isLoading={fitnessLoad.isLoading && !fitness} error={fitnessLoad.error} onRetry={fitnessLoad.reload} />
        {fitness && (
          <div style={{ opacity: fitnessLoad.isLoading ? 0.55 : 1 }}>
            <FitnessCharts fitness={fitness} timeOff={timeOff} />
          </div>
        )}
        <TimeOffPanel
          timeOffLoad={timeOffLoad}
          today={today}
          onAdd={() => setTimeOffForm({ period: null })}
          onEdit={(period) => setTimeOffForm({ period })}
          onChanged={onTimeOffChanged}
        />
      </section>

      <div className="area-season">
        <SeasonPanel />
      </div>

      <section className="area-intensity stack" aria-labelledby="intensity">
        <h2 id="intensity" className="section-title">
          Easy vs hard, by week
        </h2>
        {fitness && (
          <div style={{ opacity: fitnessLoad.isLoading ? 0.55 : 1 }}>
            <IntensityWeeks fitness={fitness} />
          </div>
        )}
      </section>

      <div className="area-gates">
        <GatesPanel syncCount={syncCount} />
      </div>

      {timeOffForm && (
        <TimeOffForm period={timeOffForm.period} today={today} onSaved={onTimeOffChanged} onClose={() => setTimeOffForm(null)} />
      )}
    </div>
  )
}
