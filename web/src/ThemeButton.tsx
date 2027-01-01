import { useState, useSyncExternalStore } from 'react'
import { Icon } from './icons'

const DARK_SYSTEM = '(prefers-color-scheme: dark)'

export function ThemeButton() {
  const isSystemDark = useSyncExternalStore(subscribeToSystemTheme, () => window.matchMedia(DARK_SYSTEM).matches)
  const [chosenTheme, setChosenTheme] = useState(document.documentElement.dataset.theme)
  const isDark = chosenTheme ? chosenTheme === 'dark' : isSystemDark

  const label = isDark ? 'Light mode' : 'Dark mode'

  function changeTheme() {
    const newTheme = isDark ? 'light' : 'dark'
    document.documentElement.dataset.theme = newTheme
    setChosenTheme(newTheme)
    localStorage.setItem('theme', newTheme)
  }

  return (
    <button type="button" className="menu-item" onClick={changeTheme} data-tip={label}>
      <Icon name={isDark ? 'light' : 'dark'} />
      <span className="menu-label">{label}</span>
    </button>
  )
}

function subscribeToSystemTheme(onChange: () => void) {
  const darkSystem = window.matchMedia(DARK_SYSTEM)
  darkSystem.addEventListener('change', onChange)
  return () => darkSystem.removeEventListener('change', onChange)
}
