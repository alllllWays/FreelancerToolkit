/**
 * 后端时间字段（OffsetDateTime / Instant）统一为 ISO-8601 字符串，
 * 前端按浏览器本地时区展示。无效或缺失值统一显示占位符，避免渲染 "Invalid Date"。
 */
const PLACEHOLDER = '—'

function toDate(value: string | null | undefined): Date | null {
  if (!value) return null
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? null : date
}

function pad(n: number): string {
  return n < 10 ? `0${n}` : String(n)
}

/** 格式化为 YYYY-MM-DD HH:mm（本地时区）。 */
export function formatDateTime(value: string | null | undefined): string {
  const date = toDate(value)
  if (!date) return PLACEHOLDER
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ` +
    `${pad(date.getHours())}:${pad(date.getMinutes())}`
}

/** 格式化为 YYYY-MM-DD（本地时区）。 */
export function formatDate(value: string | null | undefined): string {
  const date = toDate(value)
  if (!date) return PLACEHOLDER
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

/** 分钟数格式化为 "Xh Ym"，0 分钟显示 "0m"。 */
export function formatMinutes(minutes: number | null | undefined): string {
  if (minutes === null || minutes === undefined || Number.isNaN(minutes)) return PLACEHOLDER
  const total = Math.max(0, Math.round(minutes))
  const hours = Math.floor(total / 60)
  const rest = total % 60
  return hours > 0 ? `${hours}h ${rest}m` : `${rest}m`
}

export { PLACEHOLDER }
