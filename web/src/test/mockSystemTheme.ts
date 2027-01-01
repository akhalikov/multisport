export function mockSystemTheme(initialTheme: 'light' | 'dark') {
  let theme = initialTheme
  const query = new EventTarget()
  Object.defineProperty(query, 'matches', { get: () => theme === 'dark' })
  return {
    matchMedia: () => query,
    change(newTheme: 'light' | 'dark') {
      theme = newTheme
      query.dispatchEvent(new Event('change'))
    },
  }
}
