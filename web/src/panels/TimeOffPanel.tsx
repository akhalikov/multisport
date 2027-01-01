import { useState } from 'react'
import { api, type TimeOff } from '../api'
import { LoadState } from '../components'
import { addDays, daysBetween, formatDayShort, formatDayWithYear } from '../format'
import { lastKnownDay, TIME_OFF_WORD, useChange } from '../timeOff'
import type { Load } from '../useLoad'

export function CurrentTimeOff({
  period,
  today,
  onEdit,
  onChanged,
}: {
  period: TimeOff
  today: string
  onEdit: () => void
  onChanged: () => void
}) {
  const { change, isSaving, error } = useChange(onChanged)
  const { type, firstDay, lastDay, note } = period

  return (
    <section className="panel stack" aria-label={TIME_OFF_WORD[type]}>
      <h3>
        {TIME_OFF_WORD[type]} since {formatDayShort(firstDay)}
        {lastDay && `, until ${formatDayShort(lastDay)}`}
      </h3>
      <p className="muted small">You decide when it ends. The app does not guess.</p>
      <div className="choice">
        {firstDay < today && (
          <button
            className="button primary"
            disabled={isSaving}
            onClick={() => change(() => api.updateTimeOff(period.id, { type, firstDay, lastDay: addDays(today, -1), note }))}
          >
            I'm back today
          </button>
        )}
        <button className="button" onClick={onEdit}>
          Edit
        </button>
      </div>
      {error && (
        <p className="small" role="alert">
          {error}
        </p>
      )}
    </section>
  )
}

export function TimeOffPanel({
  timeOffLoad,
  today,
  onAdd,
  onEdit,
  onChanged,
}: {
  timeOffLoad: Load<TimeOff[]>
  today: string
  onAdd: () => void
  onEdit: (period: TimeOff) => void
  onChanged: () => void
}) {
  const { data: periods, error, isLoading, reload } = timeOffLoad

  return (
    <section aria-label="Time off">
      <div className="time-off-head">
        <p className="muted">Days without normal training, newest first.</p>
        <button className="button" onClick={onAdd}>
          Add time off
        </button>
      </div>
      <LoadState isLoading={isLoading && !periods} error={error} onRetry={reload} />
      {periods?.length === 0 && <p className="muted small">Nothing yet. Sickness, travel and family days go here.</p>}
      {periods && periods.length > 0 && (
        <ul className="time-off-list">
          {periods.map((period) => (
            <TimeOffRow key={period.id} period={period} today={today} onEdit={() => onEdit(period)} onChanged={onChanged} />
          ))}
        </ul>
      )}
    </section>
  )
}

function TimeOffRow({
  period,
  today,
  onEdit,
  onChanged,
}: {
  period: TimeOff
  today: string
  onEdit: () => void
  onChanged: () => void
}) {
  const [isAsking, setIsAsking] = useState(false)
  const { change, isSaving, error } = useChange(onChanged)
  const firstDay = formatDayWithYear(period.firstDay, today)
  const days = daysBetween(period.firstDay, lastKnownDay(period, today)) + 1

  return (
    <li>
      <strong>{TIME_OFF_WORD[period.type]}</strong>
      <span>{period.lastDay ? `${firstDay} to ${formatDayWithYear(period.lastDay, today)}` : `since ${firstDay}`}</span>
      <span className="muted">
        {days} {days === 1 ? 'day' : 'days'}
        {!period.lastDay && ' so far'}
      </span>
      <span className="muted">{period.note}</span>
      {isAsking ? (
        <span className="choice" role="group" aria-label="Confirm the delete">
          <button className="button primary" disabled={isSaving} onClick={() => change(() => api.deleteTimeOff(period.id))}>
            Yes, delete it
          </button>
          <button className="button" disabled={isSaving} onClick={() => setIsAsking(false)}>
            Cancel
          </button>
        </span>
      ) : (
        <span className="choice">
          <button className="link-button" onClick={onEdit}>
            Edit
          </button>
          <button className="link-button" onClick={() => setIsAsking(true)}>
            Delete
          </button>
        </span>
      )}
      {error && (
        <p className="small" role="alert">
          {error}
        </p>
      )}
    </li>
  )
}
