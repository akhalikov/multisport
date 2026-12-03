// API dates are ISO calendar dates. Parse them as local dates, so no time zone moves them by a day.
export function parseDate(isoDate: string): Date {
  const [year, month, day] = isoDate.split('-').map(Number)
  return new Date(year, month - 1, day ?? 1)
}

export function formatDayLong(isoDate: string): string {
  return parseDate(isoDate).toLocaleDateString('en-GB', { weekday: 'long', day: 'numeric', month: 'long' })
}

export function formatDayShort(isoDate: string): string {
  return parseDate(isoDate).toLocaleDateString('en-GB', { day: 'numeric', month: 'short' })
}

export function formatMonth(isoMonth: string): string {
  return parseDate(isoMonth).toLocaleDateString('en-GB', { month: 'short', year: 'numeric' })
}

export function formatMonthRange(fromMonth: string, toMonth: string): string {
  return fromMonth === toMonth ? formatMonth(fromMonth) : `${formatMonth(fromMonth)} to ${formatMonth(toMonth)}`
}

export function formatNumber(value: number | null, decimals = 0): string {
  if (value === null) return 'Not yet'
  const text = Math.abs(value).toLocaleString('en-GB', { minimumFractionDigits: decimals, maximumFractionDigits: decimals })
  return value < 0 && Number(text) !== 0 ? `\u2212${text}` : text
}

export function formatHours(hours: number): string {
  return `${hours.toLocaleString('en-GB', { maximumFractionDigits: 1 })} h`
}

export function formatPercent(share: number): string {
  return `${Math.round(share * 100)}%`
}

export function addDays(isoDate: string, days: number): string {
  const date = parseDate(isoDate)
  date.setDate(date.getDate() + days)
  return toIsoDate(date)
}

export function toIsoDate(date: Date): string {
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${date.getFullYear()}-${month}-${day}`
}
