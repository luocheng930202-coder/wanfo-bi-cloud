/** Run audit timestamps are stored as UTC. Legacy API omitted its zone. */
export function formatAiRunTime(value: unknown): string {
  if (typeof value !== 'string' || !value.trim()) return '—'
  const raw = value.trim()
  const date = new Date(/(?:Z|[+-]\d{2}:?\d{2})$/i.test(raw) ? raw : `${raw.replace(' ', 'T')}Z`)
  if (Number.isNaN(date.getTime())) return '—'
  return new Intl.DateTimeFormat('zh-CN', { timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23' }).format(date)
}
