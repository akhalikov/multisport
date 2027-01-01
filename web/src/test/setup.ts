import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterEach, beforeEach, vi } from 'vitest'
import { mockSystemTheme } from './mockSystemTheme'

// jsdom has no matchMedia.
beforeEach(() => {
  vi.stubGlobal('matchMedia', mockSystemTheme('light').matchMedia)
})

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
  localStorage.clear()
  delete document.documentElement.dataset.theme
})
