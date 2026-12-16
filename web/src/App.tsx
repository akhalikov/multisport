import { useState } from 'react'
import { api } from './api'
import { LoadState } from './components'
import { addDays, formatDayLong, toIsoDate } from './format'
import { LoginScreen } from './LoginScreen'
import { FitnessCharts, IntensityWeeks, RangeButtons } from './panels/FitnessPanels'
import { GatesPanel } from './panels/GatesPanel'
import { SeasonPanel } from './panels/SeasonPanel'
import { TodayPanel } from './panels/TodayPanel'
import { WeekPanel } from './panels/WeekPanel'
import { NotLoggedInContext, useLoad } from './useLoad'

export function App() {
  const [isLoggedOut, setIsLoggedOut] = useState(false)
  const [sessionCount, setSessionCount] = useState(0)

  if (isLoggedOut) {
    return (
      <LoginScreen
        onLoggedIn={() => {
          setIsLoggedOut(false)
          setSessionCount((count) => count + 1)
        }}
      />
    )
  }

  return (
    <NotLoggedInContext.Provider value={() => setIsLoggedOut(true)}>
      <Dashboard key={sessionCount} />
    </NotLoggedInContext.Provider>
  )
}

function Dashboard() {
  const [rangeDays, setRangeDays] = useState(91)
  const today = toIsoDate(new Date())
  const from = addDays(today, -rangeDays)
  const fitnessLoad = useLoad(() => api.getFitness(from, today), [from, today])
  const fitness = fitnessLoad.data

  return (
    <div className="dashboard">
      <header className="dashboard-header">
        <h1>Multisport</h1>
        <p className="muted">{formatDayLong(today)}</p>
      </header>

      <div className="area-today">
        <TodayPanel />
      </div>

      <section className="area-fitness stack" aria-labelledby="fitness">
        <div className="section-head">
          <h2 id="fitness" className="section-title">
            Fitness
          </h2>
          <RangeButtons rangeDays={rangeDays} onChange={setRangeDays} />
        </div>
        <LoadState isLoading={fitnessLoad.isLoading && !fitness} error={fitnessLoad.error} onRetry={fitnessLoad.reload} />
        {fitness && (
          <div style={{ opacity: fitnessLoad.isLoading ? 0.55 : 1 }}>
            <FitnessCharts fitness={fitness} />
          </div>
        )}
      </section>

      <div className="area-week">
        <WeekPanel today={today} />
      </div>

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
        <GatesPanel />
      </div>
    </div>
  )
}
