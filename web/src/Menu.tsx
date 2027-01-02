import { useState } from 'react'
import { api } from './api'
import { GarminSyncStatus } from './GarminSyncStatus'
import { FlameIcon, Icon } from './icons'
import { LogoutButton } from './LogoutButton'
import { PAGES, type Page } from './pages/pages'
import { ThemeButton } from './ThemeButton'
import { useLoad } from './useLoad'

const WIDE_SCREEN_PX = 1000

export function useMenuOpen() {
  const [isOpen, setIsOpen] = useState(() => {
    const savedMenu = localStorage.getItem('menu')
    return savedMenu ? savedMenu === 'open' : window.innerWidth > WIDE_SCREEN_PX
  })

  function toggleMenu() {
    localStorage.setItem('menu', isOpen ? 'collapsed' : 'open')
    setIsOpen(!isOpen)
  }

  return { isOpen, toggleMenu }
}

export function Menu({ page, isOpen, changeCount, onSynced }: { page: Page; isOpen: boolean; changeCount: number; onSynced: () => void }) {
  return (
    <div className={`menu${isOpen ? '' : ' collapsed'}`}>
      <MenuHeader changeCount={changeCount} />
      <nav aria-label="Pages">
        <ul>
          {PAGES.map(({ key, label }) => (
            <li key={key}>
              <a className="menu-item" href={`#${key}`} aria-current={key === page ? 'page' : undefined} data-tip={label}>
                <Icon name={key} />
                <span className="menu-label">{label}</span>
              </a>
            </li>
          ))}
        </ul>
      </nav>
      <div className="menu-foot">
        <GarminSyncStatus onSynced={onSynced} />
        <ThemeButton />
        <LogoutButton />
      </div>
    </div>
  )
}

function MenuHeader({ changeCount }: { changeCount: number }) {
  const { data: athlete } = useLoad(() => api.getAthlete(), [changeCount])
  const streak = athlete?.streak

  return (
    <div className="menu-header">
      <a className="menu-home" href="#today" aria-label="Multisport, go to Today" data-tip="Today">
        <img src="/logo.svg" alt="" />
        <span className="menu-brand">
          <strong>Multisport</strong>
          {athlete && <span className="muted small">{athlete.name}</span>}
        </span>
      </a>
      {streak && (
        <p className="streak" data-tip={`${streak.weeks} ${streak.weeks === 1 ? 'week' : 'weeks'} in a row${streak.paused ? ', paused' : ''}`}>
          <span className="visually-hidden">Training streak: </span>
          <FlameIcon />
          <strong>{streak.weeks}</strong>
          <span className="streak-word">{streak.paused ? ' paused' : streak.weeks === 1 ? ' week' : ' weeks'}</span>
        </p>
      )}
    </div>
  )
}
