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
  GO: 'Enter the race',
  PENDING: 'Not decided yet',
  DEFER: 'Defer the race',
}

export function GatesPanel({ syncCount }: { syncCount: number }) {
  const { data: gates, error, isLoading, reload } = useLoad(() => api.getGates(), [syncCount])

  return (
    <section className="stack" aria-labelledby="gates">
      <h2 id="gates" className="section-title">
        Gates to the 70.3
      </h2>
      <LoadState isLoading={isLoading && !gates} error={error} onRetry={reload} />
      {gates && <GatesContent gates={gates} onConfirmed={reload} />}
    </section>
  )
}

function GatesContent({ gates, onConfirmed }: { gates: Gates; onConfirmed: () => void }) {
  return (
    <>
      <p className="muted small">The app proposes a gate when your data looks like it; only you mark it passed.</p>

      <div className="panel stack">
        <h3>Go / no-go: {DECISION_LABEL[gates.goNoGo.decision]}</h3>
        <p>{gates.goNoGo.message}</p>
        <p className="muted small">
          Needs {gates.goNoGo.requiredGates.join(', ')} by {formatDayLong(gates.goNoGo.decideBy)}.
        </p>
      </div>

      <h3>The condition, this week</h3>
      {gates.condition.breaches.length === 0 ? (
        <p>No breaches this week. Until {formatDayShort(gates.condition.until)}, triathlon work stays inside the limits.</p>
      ) : (
        <ul>
          {gates.condition.breaches.map((breach) => (
            <li key={`${breach.weekStart}-${breach.activityId}-${breach.message}`}>{breach.message}</li>
          ))}
        </ul>
      )}

      <h3>The ladder</h3>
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
      else setError(caught instanceof Error ? caught.message : 'The gate was not saved.')
    } finally {
      setIsSaving(false)
    }
  }

  return (
    <li>
      <span className={`trail-marker ${gate.state.toLowerCase()}`} aria-hidden="true" />
      <div className="gate-head">
        <span className="gate-key">{gate.key}</span>
        <span>{gate.title}</span>
      </div>
      <p className="small">
        <strong>{STATE_LABEL[gate.state]}</strong>
        <span className="muted">, target {formatMonthRange(gate.targetFrom, gate.targetTo)}</span>
        {gate.behindSchedule && <span className="tag">Past its target</span>}
      </p>
      {gate.evidence && <p className="small muted">{gate.evidence}</p>}
      {gate.state !== 'PASSED' &&
        (isAsking ? (
          <div className="choice" role="group" aria-label={`Confirm ${gate.key}`}>
            <button className="button primary" onClick={confirm} disabled={isSaving}>
              Yes, I did {gate.key}
            </button>
            <button className="button" onClick={() => setIsAsking(false)} disabled={isSaving}>
              Cancel
            </button>
          </div>
        ) : (
          <button className={gate.state === 'CANDIDATE' ? 'button' : 'link-button'} onClick={() => setIsAsking(true)}>
            {gate.state === 'CANDIDATE' ? `Mark ${gate.key} as passed` : `I did ${gate.key}`}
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
