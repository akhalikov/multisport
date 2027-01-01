import { useCallback, useState } from 'react'
import { api, type TimeOff } from './api'
import { formatDayLong, mondayOf, toIsoDate } from './format'
import { Icon } from './icons'
import { LoginScreen } from './LoginScreen'
import { Menu, useMenuOpen } from './Menu'
import { FitnessPage } from './pages/FitnessPage'
import { GoalsPage } from './pages/GoalsPage'
import { PAGES, usePage } from './pages/pages'
import { PlanPage } from './pages/PlanPage'
import { SessionPanel } from './panels/SessionPanel'
import { TimeOffPanel } from './panels/TimeOffPanel'
import { TodayPanel } from './panels/TodayPanel'
import { WeekPanel } from './panels/WeekPanel'
import { TimeOffForm } from './TimeOffForm'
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
  const page = usePage()
  const { isOpen, toggleMenu } = useMenuOpen()
  const [legsSore, setLegsSore] = useState<boolean | undefined>(undefined)
  const today = toIsoDate(new Date())
  const [selectedDay, setSelectedDay] = useState(today)
  const [syncCount, setSyncCount] = useState(0)
  const [timeOffChangeCount, setTimeOffChangeCount] = useState(0)
  const onSynced = useCallback(() => setSyncCount((count) => count + 1), [])
  const todayLoad = useLoad(() => api.getToday(legsSore), [legsSore, syncCount, timeOffChangeCount])
  const weekLoad = useLoad(() => api.getWeekSessions(mondayOf(today)), [today, syncCount])
  const timeOffLoad = useLoad(() => api.getTimeOff(), [timeOffChangeCount])
  const [timeOffForm, setTimeOffForm] = useState<{ period: TimeOff | null } | null>(null)
  const timeOff = timeOffLoad.data ?? []

  function onTimeOffChanged() {
    setTimeOffForm(null)
    setTimeOffChangeCount((count) => count + 1)
  }

  return (
    <div className="dashboard">
      <Menu page={page} isOpen={isOpen} changeCount={syncCount + timeOffChangeCount} onSynced={onSynced} />
      <main>
        <header className="page-header">
          <button className="menu-toggle" aria-label={isOpen ? 'Collapse the menu' : 'Open the menu'} aria-expanded={isOpen} onClick={toggleMenu}>
            <Icon name="menu" />
          </button>
          <h1>{PAGES.find(({ key }) => key === page)?.label}</h1>
          <p className="muted">{formatDayLong(today)}</p>
        </header>

        {page === 'today' && (
          <div className="page today-page">
            <TodayPanel
              todayLoad={todayLoad}
              legsSore={legsSore}
              onLegsSore={setLegsSore}
              timeOff={timeOff}
              onAddTimeOff={() => setTimeOffForm({ period: null })}
              onEditTimeOff={(period) => setTimeOffForm({ period })}
              onTimeOffChanged={onTimeOffChanged}
            />
            <SessionPanel
              day={selectedDay}
              today={today}
              weekLoad={weekLoad}
              todayLoad={todayLoad}
              onBackToToday={() => setSelectedDay(today)}
            />
            <div className="area-week">
              <WeekPanel weekLoad={weekLoad} today={today} selectedDay={selectedDay} onSelectDay={setSelectedDay} timeOff={timeOff} />
            </div>
          </div>
        )}
        {page === 'plan' && <PlanPage today={today} timeOff={timeOff} syncCount={syncCount} />}
        {page === 'fitness' && <FitnessPage today={today} readiness={todayLoad.data} timeOff={timeOff} syncCount={syncCount} />}
        {page === 'goals' && <GoalsPage today={today} syncCount={syncCount} />}
        {page === 'time-off' && (
          <div className="page">
            <TimeOffPanel
              timeOffLoad={timeOffLoad}
              today={today}
              onAdd={() => setTimeOffForm({ period: null })}
              onEdit={(period) => setTimeOffForm({ period })}
              onChanged={onTimeOffChanged}
            />
          </div>
        )}
      </main>

      {timeOffForm && (
        <TimeOffForm period={timeOffForm.period} today={today} onSaved={onTimeOffChanged} onClose={() => setTimeOffForm(null)} />
      )}
    </div>
  )
}
