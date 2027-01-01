import { useContext, useState } from 'react'
import { api, ApiError, NotLoggedInError, type Gate, type Gates } from '../api'
import { LoadState } from '../components'
import { formatDayLong, formatDayShort, formatMonthRange } from '../format'
import { NotLoggedInContext, useLoad } from '../useLoad'

const STATE_LABEL: Record<Gate['state'], string> = {
  OPEN: 'Not reached yet',
  CANDIDATE: 'Looks done, waiting for you',
  PASSED: 'Passed',
}

const DECISION_LABEL: Record<Gates['goNoGo']['decision'], string> = {
  GO: 'Yes',
  PENDING: 'Not decided yet',
  DEFER: 'Not this year',
}

export function GatesPanel({ syncCount }: { syncCount: number }) {
  const { data: gates, error, isLoading, reload } = useLoad(() => api.getGates(), [syncCount])

  return (
    <section className="stack" aria-labelledby="gates">
      <h2 id="gates" className="section-title">
        Checkpoints on the way to the 70.3
      </h2>
      <LoadState isLoading={isLoading && !gates} error={error} onRetry={reload} />
      {gates && <GatesContent gates={gates} onConfirmed={reload} />}
    </section>
  )
}

function GatesContent({ gates, onConfirmed }: { gates: Gates; onConfirmed: () => void }) {
  const missingGates = gates.gates.filter((gate) => gates.goNoGo.missing.includes(gate.key))

  return (
    <>
      <p className="muted small">Each one is a skill that you need for the race. The app says when your data looks like you did it. Only you mark it as passed.</p>

      <div className="panel stack">
        <h3>Enter the 70.3? {DECISION_LABEL[gates.goNoGo.decision]}</h3>
        <p>{gates.goNoGo.message}</p>
        {missingGates.length > 0 && (
          <ul>
            {missingGates.map((gate) => (
              <li key={gate.key}>{gate.title}</li>
            ))}
          </ul>
        )}
        <p className="muted small">
          Decide by {formatDayLong(gates.goNoGo.decideBy)} {gates.goNoGo.decideBy.slice(0, 4)}.
        </p>
      </div>

      <h3>Swim and run limits, this week</h3>
      {gates.condition.breaches.length === 0 ? (
        <p>This week is inside the limits. They keep the bike first and end on {formatDayShort(gates.condition.until)}.</p>
      ) : (
        <ul>
          {gates.condition.breaches.map((breach) => (
            <li key={`${breach.weekStart}-${breach.activityId}-${breach.message}`}>{breach.message}</li>
          ))}
        </ul>
      )}

      <h3>All checkpoints</h3>
      <ol className="trail">
        {gates.gates.map((gate) => (
          <GateStep key={gate.key} gate={gate} onConfirmed={onConfirmed} />
        ))}
      </ol>
    </>
  )
}

function GateStep({ gate, onConfirmed }: { gate: Gate; onConfirmed: () => void }) {
  const onNotLoggedIn = useContext(NotLoggedInContext)
  const [isAsking, setIsAsking] = useState(false)
  const [isSaving, setIsSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const confirmLabel = gate.state === 'CANDIDATE' ? 'Mark as passed' : 'I did this'

  async function confirm() {
    setIsSaving(true)
    setError(null)
    try {
      await api.createGateConfirmation(gate.key)
      setIsAsking(false)
      onConfirmed()
    } catch (caught) {
      if (caught instanceof NotLoggedInError) onNotLoggedIn()
      else if (caught instanceof ApiError && caught.status === 409) onConfirmed()
      else setError(caught instanceof Error ? caught.message : 'The checkpoint was not saved.')
    } finally {
      setIsSaving(false)
    }
  }

  return (
    <li>
      <span className={`trail-marker ${gate.state.toLowerCase()}`} aria-hidden="true" />
      <strong>{gate.title}</strong>
      <p className="small">
        {STATE_LABEL[gate.state]}
        <span className="muted">, target {formatMonthRange(gate.targetFrom, gate.targetTo)}</span>
        {gate.behindSchedule && <span className="tag">Past its target</span>}
      </p>
      {gate.evidence && <p className="small muted">{gate.evidence}</p>}
      {gate.state !== 'PASSED' &&
        (isAsking ? (
          <div className="choice" role="group" aria-label={`Confirm: ${gate.title}`}>
            <button className="button primary" onClick={confirm} disabled={isSaving}>
              Yes, I did it
            </button>
            <button className="button" onClick={() => setIsAsking(false)} disabled={isSaving}>
              Cancel
            </button>
          </div>
        ) : (
          <button
            className={gate.state === 'CANDIDATE' ? 'button' : 'link-button'}
            aria-label={`${confirmLabel}: ${gate.title}`}
            onClick={() => setIsAsking(true)}
          >
            {confirmLabel}
          </button>
        ))}
      {error && (
        <p className="small" role="alert">
          {error}
        </p>
      )}
    </li>
  )
}
