const shanghaiFormatter = new Intl.DateTimeFormat('en-CA', {
  timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit',
  hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23'
})

function validateDate(text) {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(text)
  if (!match) throw new Error('日期格式应为 YYYY-MM-DD')
  const [, year, month, day] = match.map(Number)
  const date = new Date(Date.UTC(year, month - 1, day))
  if (date.getUTCFullYear() !== year || date.getUTCMonth() !== month - 1 || date.getUTCDate() !== day) {
    throw new Error('日期无效')
  }
  return text
}

function shanghaiParts(value) {
  const date = value instanceof Date ? value : new Date(value)
  if (!Number.isFinite(date.getTime())) throw new Error('日期或时间无效')
  return Object.fromEntries(shanghaiFormatter.formatToParts(date).map(part => [part.type, part.value]))
}

export function toDateOnly(value) {
  if (value === null || value === undefined || value === '') return null
  if (typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value)) return validateDate(value)
  if (typeof value === 'string' && /^\d{4}-\d{2}-\d{2}[T ]\d{2}:\d{2}(?::\d{2}(?:\.\d+)?)?$/.test(value)) return validateDate(value.slice(0, 10))
  if (typeof value === 'string' && /^\d{4}-\d{2}-\d{2}/.test(value)) validateDate(value.slice(0, 10))
  const parts = shanghaiParts(value)
  return `${parts.year}-${parts.month}-${parts.day}`
}

export function toShanghaiDateTime(value) {
  if (value === null || value === undefined || value === '') return null
  if (typeof value === 'string') {
    if (/^\d{4}-\d{2}-\d{2}$/.test(value)) return `${validateDate(value)}T00:00:00+08:00`
    const local = /^(\d{4}-\d{2}-\d{2})[T ](\d{2}):(\d{2})(?::(\d{2})(?:\.\d+)?)?$/.exec(value)
    if (local) {
      validateDate(local[1])
      if (Number(local[2]) > 23 || Number(local[3]) > 59 || Number(local[4] || 0) > 59) throw new Error('时间无效')
      return `${local[1]}T${local[2]}:${local[3]}:${local[4] || '00'}+08:00`
    }
    if (/^\d{4}-\d{2}-\d{2}/.test(value)) validateDate(value.slice(0, 10))
  }
  const parts = shanghaiParts(value)
  return `${parts.year}-${parts.month}-${parts.day}T${parts.hour}:${parts.minute}:${parts.second}+08:00`
}
