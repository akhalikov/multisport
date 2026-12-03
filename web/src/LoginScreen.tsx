import { useState, type FormEvent } from 'react'
import { api } from './api'
import { Blaze } from './components'

export function LoginScreen({ onLoggedIn }: { onLoggedIn: () => void }) {
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [isSending, setIsSending] = useState(false)

  async function logIn(event: FormEvent) {
    event.preventDefault()
    setIsSending(true)
    setError(null)
    try {
      await api.createSession(password)
      onLoggedIn()
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Login failed.')
    } finally {
      setIsSending(false)
    }
  }

  return (
    <main className="login">
      <Blaze verdict="GO" size="small" />
      <h1>Multisport</h1>
      <form className="stack" onSubmit={logIn}>
        <label htmlFor="password">Password</label>
        <input
          id="password"
          type="password"
          autoComplete="current-password"
          value={password}
          onChange={(event) => setPassword(event.target.value)}
          required
        />
        {error && <p role="alert">{error}</p>}
        <button className="button primary" type="submit" disabled={isSending || password === ''}>
          Log in
        </button>
      </form>
    </main>
  )
}
