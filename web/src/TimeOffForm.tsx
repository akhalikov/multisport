import { useEffect, useRef, useState, type FormEvent } from 'react'
import { api, type TimeOff, type TimeOffType } from './api'
import { TIME_OFF_WORD, useChange } from './timeOff'

export function TimeOffForm({
  period,
  today,
  onSaved,
  onClose,
}: {
  period: TimeOff | null
  today: string
  onSaved: () => void
  onClose: () => void
}) {
  const dialogRef = useRef<HTMLDialogElement>(null)
  const [type, setType] = useState<TimeOffType>(period?.type ?? 'SICKNESS')
  const [firstDay, setFirstDay] = useState(period?.firstDay ?? today)
  const [lastDay, setLastDay] = useState(period?.lastDay ?? '')
  const [note, setNote] = useState(period?.note ?? '')
  const { change, isSaving, error } = useChange(onSaved)

  useEffect(() => dialogRef.current?.showModal(), [])

  function save(event: FormEvent) {
    event.preventDefault()
    const newPeriod = { type, firstDay, lastDay: lastDay || null, note: note.trim() || null }
    void change(() => (period ? api.updateTimeOff(period.id, newPeriod) : api.createTimeOff(newPeriod)))
  }

  return (
    <dialog ref={dialogRef} className="time-off-form" aria-labelledby="time-off-form" onClose={onClose}>
      <form className="stack" onSubmit={save}>
        <h2 id="time-off-form">{period ? 'Edit time off' : 'Add time off'}</h2>
        <div className="choice" role="group" aria-label="Type">
          {(Object.keys(TIME_OFF_WORD) as TimeOffType[]).map((option) => (
            <button key={option} type="button" className="button" aria-pressed={option === type} onClick={() => setType(option)}>
              {TIME_OFF_WORD[option]}
            </button>
          ))}
        </div>
        <p className="muted small">
          {type === 'TRAVEL'
            ? 'You can still train. The daily call works as usual.'
            : 'No training on these days. The daily call is "Off".'}
        </p>
        <div className="time-off-dates">
          <label>
            First day
            <input type="date" required value={firstDay} onChange={(event) => setFirstDay(event.target.value)} />
          </label>
          <label>
            Last day
            <input type="date" min={firstDay} value={lastDay} onChange={(event) => setLastDay(event.target.value)} />
          </label>
        </div>
        <p className="muted small">Leave the last day empty if you do not know it yet.</p>
        <label>
          Note (optional)
          <input type="text" value={note} onChange={(event) => setNote(event.target.value)} />
        </label>
        {error && <p role="alert">{error}</p>}
        <div className="choice">
          <button className="button primary" disabled={isSaving}>
            Save
          </button>
          <button type="button" className="button" onClick={onClose}>
            Cancel
          </button>
        </div>
      </form>
    </dialog>
  )
}
