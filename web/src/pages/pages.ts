import { useEffect, useState } from 'react'

export const PAGES = [
  { key: 'today', label: 'Today' },
  { key: 'plan', label: 'Plan' },
  { key: 'fitness', label: 'Fitness' },
  { key: 'goals', label: 'Goals' },
  { key: 'time-off', label: 'Time off' },
] as const

export type Page = (typeof PAGES)[number]['key']

function pageInAddress(): Page {
  return PAGES.find(({ key }) => window.location.hash === `#${key}`)?.key ?? 'today'
}

export function usePage(): Page {
  const [page, setPage] = useState(pageInAddress)

  useEffect(() => {
    function onHashChange() {
      setPage(pageInAddress())
      window.scrollTo(0, 0)
    }
    window.addEventListener('hashchange', onHashChange)
    return () => window.removeEventListener('hashchange', onHashChange)
  }, [])

  return page
}
