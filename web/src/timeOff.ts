import { useContext, useState } from 'react'
import { NotLoggedInError, type TimeOff, type TimeOffType } from './api'
import { NotLoggedInContext } from './useLoad'

export const TIME_OFF_WORD: Record<TimeOffType, string> = {
  SICKNESS: 'Sickness',
  INJURY: 'Injury',
  TRAVEL: 'Travel',
  FAMILY: 'Family',
  OTHER: 'Other',
}

export function lastKnownDay(period: TimeOff, today: string): string {
  return period.lastDay ?? today
}

export function timeOffOn(day: string, periods: TimeOff[], today: string): TimeOff[] {
  return periods.filter((period) => day >= period.firstDay && day <= lastKnownDay(period, today))
}

export function useChange(onChanged: () => void) {
  const onNotLoggedIn = useContext(NotLoggedInContext)
  const [isSaving, setIsSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function change(sendChange: () => Promise<unknown>) {
    setIsSaving(true)
    setError(null)
    try {
      await sendChange()
      onChanged()
    } catch (caught) {
      if (caught instanceof NotLoggedInError) onNotLoggedIn()
      else setError(caught instanceof Error ? caught.message : 'The time off was not saved.')
    } finally {
      setIsSaving(false)
    }
  }

  return { change, isSaving, error }
}
