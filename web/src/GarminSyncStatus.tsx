import { useContext, useEffect, useRef, useState } from 'react'
import { api, NotLoggedInError, type GarminSync } from './api'
import { formatDayTime } from './format'
import { Icon } from './icons'
import { NotLoggedInContext, useLoad } from './useLoad'

const GARMIN_KEY_PAGE = 'https://connect.garmin.com/app/settings/personalApiToken'
const RUNNING_RELOAD_MS = 3000

export function GarminSyncStatus({ onSynced }: { onSynced: () => void }) {
  const onNotLoggedIn = useContext(NotLoggedInContext)
  const { data: garminSync, error, reload } = useLoad(() => api.getGarminSync(), [])
  const [isStarting, setIsStarting] = useState(false)
  const [startError, setStartError] = useState<string | null>(null)
  const shownSync = useRef<GarminSync | null>(null)

  useEffect(() => {
    if (!garminSync) return
    if (shownSync.current && shownSync.current.lastSyncAt !== garminSync.lastSyncAt) onSynced()
    shownSync.current = garminSync
  }, [garminSync, onSynced])

  const isRunning = garminSync?.running ?? false
  useEffect(() => {
    if (!isRunning) return
    const timer = setInterval(reload, RUNNING_RELOAD_MS)
    return () => clearInterval(timer)
  }, [isRunning, reload])

  async function startSync() {
    setIsStarting(true)
    setStartError(null)
    try {
      await api.createGarminSync()
      reload()
    } catch (caught) {
      if (caught instanceof NotLoggedInError) onNotLoggedIn()
      else setStartError(caught instanceof Error ? caught.message : 'The sync did not start.')
    } finally {
      setIsStarting(false)
    }
  }

  if (!garminSync) return error ? <p className="menu-status small muted">The Garmin sync status did not load.</p> : null

  const tip = isRunning ? 'Garmin is syncing' : garminSync.lastFailure ? 'Garmin sync failed. Open the menu to see why.' : 'Sync now'

  return (
    <div>
      {garminSync.enabled && (
        <button type="button" className="menu-item" onClick={startSync} disabled={isStarting || isRunning} data-tip={tip}>
          <Icon name="sync" />
          {garminSync.lastFailure && !isRunning && <span className="menu-mark" aria-hidden="true" />}
          <span className="menu-label">Sync now</span>
        </button>
      )}
      <p className="menu-status small muted" role="status">
        <SyncMessage garminSync={garminSync} />
      </p>
      {startError && (
        <p className="menu-message small" role="alert">
          {startError}
        </p>
      )}
    </div>
  )
}

function SyncMessage({ garminSync }: { garminSync: GarminSync }) {
  const { enabled, running, lastSyncAt, lastFailure, lastSuccessAt } = garminSync
  if (!enabled) return 'Garmin sync is off: the app has no key.'
  if (running) return 'Garmin is syncing…'
  if (!lastSyncAt) return 'Garmin has not synced yet.'
  if (!lastFailure) return `Garmin synced ${formatDayTime(lastSyncAt)}`
  if (lastFailure === 'KEY_REFUSED') {
    return (
      <>
        Garmin refused the key. <a href={GARMIN_KEY_PAGE}>Create a new one.</a>
      </>
    )
  }
  const failed = `Garmin sync failed ${formatDayTime(lastSyncAt)}.`
  return lastSuccessAt ? `${failed} Last good sync: ${formatDayTime(lastSuccessAt)}.` : failed
}
