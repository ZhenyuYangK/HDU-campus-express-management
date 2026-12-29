function iso(date: Date): string {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

export function todayDate(): string {
  return iso(new Date())
}

export function monthStartDate(): string {
  const now = new Date()
  return iso(new Date(now.getFullYear(), now.getMonth(), 1))
}

export function displayTime(value: string | null): string {
  return value ? value.slice(0, 19).replace('T', ' ') : '—'
}
