import { api, type GarminSync } from './api'
import { formatDayTime } from './format'
import { useLoad } from './useLoad'

const GARMIN_KEY_PAGE = 'https://connect.garmin.com/app/settings/personalApiToken'

export function GarminSyncStatus() {
  const { data: garminSync, error } = useLoad(() => api.getGarminSync(), [])

  if (garminSync?.enabled && garminSync.lastFailure === 'KEY_REFUSED') {
    return (
      <p className="small garmin-sync">
        Garmin refused the key. <a href={GARMIN_KEY_PAGE}>Create a new one.</a>
      </p>
    )
  }
  const message = garminSync ? messageOf(garminSync) : error && 'The Garmin sync status did not load.'
  return message ? <p className="small muted garmin-sync">{message}</p> : null
}

function messageOf({ enabled, lastSyncAt, lastFailure, lastSuccessAt }: GarminSync): string {
  if (!enabled) return 'Garmin sync is off: the app has no key.'
  if (!lastSyncAt) return 'Garmin has not synced yet.'
  if (!lastFailure) return `Garmin synced ${formatDayTime(lastSyncAt)}`
  const failed = `Garmin sync failed ${formatDayTime(lastSyncAt)}.`
  return lastSuccessAt ? `${failed} Last good sync: ${formatDayTime(lastSuccessAt)}.` : failed
}
