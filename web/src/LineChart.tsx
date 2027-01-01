import { useEffect, useRef, useState, type KeyboardEvent, type PointerEvent, type RefObject } from 'react'
import type { TimeOff } from './api'
import { formatDayShort, formatNumber, parseDate } from './format'
import { lastKnownDay, TIME_OFF_WORD, timeOffOn } from './timeOff'

export interface Series {
  label: string
  color: string
  values: number[]
}

interface Props {
  title: string
  dates: string[]
  series: Series[]
  showZero?: boolean
  timeOff?: TimeOff[]
}

const DEFAULT_WIDTH = 640
const HEIGHT = 200
const PAD = { top: 8, right: 44, bottom: 22, left: 30 }

function niceTicks(min: number, max: number, count = 4): number[] {
  const span = max - min || 1
  const rawStep = span / count
  const magnitude = 10 ** Math.floor(Math.log10(rawStep))
  const step = [1, 2, 5, 10].map((factor) => factor * magnitude).find((candidate) => candidate >= rawStep) ?? rawStep
  const ticks: number[] = []
  for (let tick = Math.ceil(min / step) * step; tick <= max + 1e-9; tick += step) ticks.push(Math.round(tick * 100) / 100)
  return ticks
}

// The viewBox follows the real width, so text and line weights stay at their pixel size on a wide screen.
function useWidth(element: RefObject<HTMLElement>): number {
  const [width, setWidth] = useState(DEFAULT_WIDTH)
  useEffect(() => {
    if (!element.current || typeof ResizeObserver === 'undefined') return
    const observer = new ResizeObserver(([entry]) => setWidth(Math.max(320, Math.round(entry.contentRect.width))))
    observer.observe(element.current)
    return () => observer.disconnect()
  }, [element])
  return width
}

export function LineChart({ title, dates, series, showZero = false, timeOff = [] }: Props) {
  const figureRef = useRef<HTMLElement>(null)
  const svgRef = useRef<SVGSVGElement>(null)
  const [activeIndex, setActiveIndex] = useState<number | null>(null)
  const chartWidth = useWidth(figureRef)

  const allValues = series.flatMap((line) => line.values)
  const minValue = Math.min(...allValues, ...(showZero ? [0] : []))
  const maxValue = Math.max(...allValues, ...(showZero ? [0] : []))
  const ticks = niceTicks(minValue, maxValue)
  const yMin = Math.min(ticks[0], minValue)
  const yMax = Math.max(ticks[ticks.length - 1], maxValue)
  const plotWidth = chartWidth - PAD.left - PAD.right
  const plotHeight = HEIGHT - PAD.top - PAD.bottom
  const x = (index: number) => PAD.left + (dates.length < 2 ? 0 : (index / (dates.length - 1)) * plotWidth)
  const y = (value: number) => PAD.top + (1 - (value - yMin) / (yMax - yMin || 1)) * plotHeight

  const lastDate = dates[dates.length - 1]
  const dayWidth = dates.length < 2 ? plotWidth : plotWidth / (dates.length - 1)
  const timeOffBands = timeOff
    .filter((period) => period.firstDay <= lastDate && lastKnownDay(period, lastDate) >= dates[0])
    .map((period, position, shownPeriods) => {
      const firstIndex = dates.findIndex((date) => date >= period.firstDay)
      const lastIndex = dates.filter((date) => date <= lastKnownDay(period, lastDate)).length - 1
      const left = Math.max(PAD.left, x(firstIndex) - dayWidth / 2)
      const right = Math.min(PAD.left + plotWidth, x(lastIndex) + dayWidth / 2)
      const label = TIME_OFF_WORD[period.type]
      const row = shownPeriods
        .slice(0, position)
        .filter((other) => other.firstDay <= lastKnownDay(period, lastDate) && lastKnownDay(other, lastDate) >= period.firstDay).length
      return { id: period.id, left, width: right - left, row, label: right - left >= label.length * 6 ? label : null }
    })

  const monthStarts = dates
    .map((date, index) => ({ date, index }))
    .filter(({ date }, position) => position === 0 || date.endsWith('-01'))

  function indexAt(clientX: number): number {
    const box = svgRef.current!.getBoundingClientRect()
    const svgX = ((clientX - box.left) / box.width) * chartWidth
    const ratio = (svgX - PAD.left) / plotWidth
    return Math.max(0, Math.min(dates.length - 1, Math.round(ratio * (dates.length - 1))))
  }

  function onKeyDown(event: KeyboardEvent) {
    if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return
    event.preventDefault()
    const start = activeIndex ?? dates.length - 1
    setActiveIndex(Math.max(0, Math.min(dates.length - 1, start + (event.key === 'ArrowLeft' ? -1 : 1))))
  }

  // End labels sit at the line ends; when two ends are close, push them apart so neither hides the other.
  const endLabelY = series
    .map((line, position) => ({ position, y: y(line.values[line.values.length - 1]) + 4 }))
    .sort((first, second) => first.y - second.y)
    .reduce<number[]>((placed, label, order, sorted) => {
      const previous = order > 0 ? placed[sorted[order - 1].position] : -Infinity
      placed[label.position] = Math.max(label.y, previous + 12)
      return placed
    }, [])

  const tooltipLeftPercent = activeIndex === null ? 0 : (x(activeIndex) / chartWidth) * 100

  return (
    <figure className="chart" style={{ margin: 0 }} ref={figureRef}>
      <svg
        ref={svgRef}
        viewBox={`0 0 ${chartWidth} ${HEIGHT}`}
        role="img"
        aria-label={`${title}. Use the arrow keys for daily values.`}
        tabIndex={0}
        onPointerMove={(event: PointerEvent) => setActiveIndex(indexAt(event.clientX))}
        onPointerDown={(event: PointerEvent) => setActiveIndex(indexAt(event.clientX))}
        onPointerLeave={() => setActiveIndex(null)}
        onKeyDown={onKeyDown}
        onBlur={() => setActiveIndex(null)}
      >
        {timeOffBands.map((band) => (
          <g key={band.id} className="time-off">
            <rect x={band.left} y={PAD.top} width={band.width} height={plotHeight} />
            {band.label && (
              <text x={band.left + band.width / 2} y={PAD.top + 12 * (band.row + 1)} textAnchor="middle">
                {band.label}
              </text>
            )}
          </g>
        ))}
        <g className="grid">
          {ticks.map((tick) => (
            <g key={tick}>
              <line x1={PAD.left} x2={chartWidth - PAD.right} y1={y(tick)} y2={y(tick)} strokeDasharray={tick === 0 && showZero ? undefined : '2 3'} />
              <text x={PAD.left - 6} y={y(tick) + 3.5} textAnchor="end">
                {tick}
              </text>
            </g>
          ))}
        </g>
        {monthStarts.map(({ date, index }) => (
          <text key={date} x={x(index)} y={HEIGHT - 6} textAnchor={index === 0 ? 'start' : 'middle'}>
            {parseDate(date).toLocaleDateString('en-GB', { month: 'short' })}
          </text>
        ))}
        {series.map((line) => (
          <g key={line.label}>
            <polyline
              fill="none"
              stroke={line.color}
              strokeWidth={2}
              strokeLinejoin="round"
              strokeLinecap="round"
              points={line.values.map((value, index) => `${x(index)},${y(value)}`).join(' ')}
            />
            {series.length > 1 && (
              <text x={x(line.values.length - 1) + 5} y={endLabelY[series.indexOf(line)]} style={{ fill: 'var(--ink)' }}>
                {line.label}
              </text>
            )}
          </g>
        ))}
        {activeIndex !== null && (
          <g>
            <line x1={x(activeIndex)} x2={x(activeIndex)} y1={PAD.top} y2={PAD.top + plotHeight} stroke="var(--ink-2)" strokeWidth={1} />
            {series.map((line) => (
              <circle key={line.label} cx={x(activeIndex)} cy={y(line.values[activeIndex])} r={4} fill={line.color} stroke="var(--surface)" strokeWidth={2} />
            ))}
          </g>
        )}
      </svg>
      {activeIndex !== null && (
        <div
          className="tooltip"
          style={{ left: `${tooltipLeftPercent}%`, transform: `translateX(${tooltipLeftPercent > 60 ? '-105%' : '5%'})` }}
          aria-live="polite"
        >
          <div className="muted small">
            {[formatDayShort(dates[activeIndex]), ...timeOffOn(dates[activeIndex], timeOff, lastDate).map((period) => TIME_OFF_WORD[period.type])].join(' · ')}
          </div>
          {series.map((line) => (
            <div className="row" key={line.label}>
              <span className="legend">
                <span className="key line" style={{ background: line.color }} />
              </span>
              <strong>{formatNumber(line.values[activeIndex], 1)}</strong>
              <span className="muted">{line.label}</span>
            </div>
          ))}
        </div>
      )}
    </figure>
  )
}
