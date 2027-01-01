import { useContext, useState } from 'react'
import { api, NotLoggedInError } from './api'
import { Icon } from './icons'
import { NotLoggedInContext } from './useLoad'

export function LogoutButton() {
  const onNotLoggedIn = useContext(NotLoggedInContext)
  const [error, setError] = useState<string | null>(null)

  async function logOut() {
    setError(null)
    try {
      await api.deleteSession()
      onNotLoggedIn()
    } catch (caught) {
      if (caught instanceof NotLoggedInError) onNotLoggedIn()
      else setError(caught instanceof Error ? caught.message : 'Something went wrong.')
    }
  }

  return (
    <>
      {error && (
        <p className="menu-message small" role="alert">
          You are still logged in. {error}
        </p>
      )}
      <button type="button" className="menu-item" onClick={logOut} data-tip="Log out">
        <Icon name="logout" />
        <span className="menu-label">Log out</span>
      </button>
    </>
  )
}
