import { useContext, useState } from 'react'
import { NotLoggedInError, type TimeOff, type TimeOffType } from './api'
import { addDays } from './format'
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

const MIN_BREAK_DAYS = 3
const DAYS_BACK = 7

export function isJustBack(periods: TimeOff[], today: string): boolean {
  const isOff = (day: string) => timeOffOn(day, periods, today).some((period) => !period.allowsTraining)
  return Array.from({ length: DAYS_BACK }, (_, index) => addDays(today, -1 - index)).some((lastDayOff) =>
    Array.from({ length: MIN_BREAK_DAYS }, (_, index) => addDays(lastDayOff, -index)).every(isOff),
  )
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
