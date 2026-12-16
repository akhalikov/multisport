import { createContext, useCallback, useContext, useEffect, useState } from 'react'
import { NotLoggedInError } from './api'

export const NotLoggedInContext = createContext<() => void>(() => {})

export interface Load<T> {
  data: T | null
  error: string | null
  isLoading: boolean
  reload: () => void
}

// A refetch keeps the last data on screen, so nothing jumps while it loads.
export function useLoad<T>(fetchData: () => Promise<T>, dependencies: unknown[]): Load<T> {
  const onNotLoggedIn = useContext(NotLoggedInContext)
  const [data, setData] = useState<T | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [isLoading, setIsLoading] = useState(true)
  const [reloadCount, setReloadCount] = useState(0)

  useEffect(() => {
    let isCurrent = true
    setIsLoading(true)
    fetchData()
      .then((result) => {
        if (!isCurrent) return
        setData(result)
        setError(null)
      })
      .catch((caught: unknown) => {
        if (!isCurrent) return
        if (caught instanceof NotLoggedInError) onNotLoggedIn()
        else setError(caught instanceof Error ? caught.message : 'Something went wrong.')
      })
      .finally(() => {
        if (isCurrent) setIsLoading(false)
      })
    return () => {
      isCurrent = false
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [...dependencies, reloadCount])

  const reload = useCallback(() => setReloadCount((count) => count + 1), [])

  // A tab left open overnight must not show yesterday's call, so coming back to it loads again.
  useEffect(() => {
    const onVisibilityChange = () => {
      if (document.visibilityState === 'visible') reload()
    }
    document.addEventListener('visibilitychange', onVisibilityChange)
    return () => document.removeEventListener('visibilitychange', onVisibilityChange)
  }, [reload])

  return { data, error, isLoading, reload }
}
