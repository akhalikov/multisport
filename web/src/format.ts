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

export function formatDayWithYear(isoDate: string, today: string): string {
  const [year] = isoDate.split('-')
  return today.startsWith(year) ? formatDayShort(isoDate) : `${formatDayShort(isoDate)} ${year}`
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

export function daysBetween(fromDate: string, toDate: string): number {
  return Math.round((parseDate(toDate).getTime() - parseDate(fromDate).getTime()) / 86_400_000)
}

export function formatDayRange(fromDate: string, toDate: string): string {
  const isOneMonth = fromDate.slice(0, 7) === toDate.slice(0, 7)
  return `${isOneMonth ? parseDate(fromDate).getDate() : formatDayShort(fromDate)} to ${formatDayShort(toDate)}`
}

export function formatCountdown(fromDate: string, toDate: string): string {
  const days = daysBetween(fromDate, toDate)
  if (days >= 14) return `${Math.round(days / 7)} weeks`
  return days === 1 ? '1 day' : `${days} days`
}

export function toIsoDate(date: Date): string {
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${date.getFullYear()}-${month}-${day}`
}

export function mondayOf(isoDate: string): string {
  const daysSinceMonday = (parseDate(isoDate).getDay() + 6) % 7
  return addDays(isoDate, -daysSinceMonday)
}

export function formatWeekday(isoDate: string): string {
  return parseDate(isoDate).toLocaleDateString('en-GB', { weekday: 'short' })
}

export function formatDuration(seconds: number): string {
  const minutes = Math.round(seconds / 60)
  if (minutes < 60) return `${minutes}\u00a0min`
  const rest = minutes % 60
  return rest === 0 ? `${minutes / 60}\u00a0h` : `${Math.floor(minutes / 60)}\u00a0h\u00a0${rest}`
}

export function formatDayTime(isoInstant: string): string {
  const instant = new Date(isoInstant)
  const isoDate = toIsoDate(instant)
  const time = instant.toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' })
  return isoDate === toIsoDate(new Date()) ? `today ${time}` : `${formatDayShort(isoDate)}, ${time}`
}
