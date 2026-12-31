import { ref } from 'vue'
import { ApiError } from '../api/http'
import type { Receipt } from '../types/inbounds'
import { useAction } from './useAction'

// A lost response must be retried with the exact same payload, even if the first write committed.
export function useParcelAction() {
  const action = useAction()
  const retry = ref<(() => void) | null>(null)
  const conflict = ref('')

  function submit(send: (id: string) => Promise<Receipt>, saved: (receipt: Receipt) => void) {
    const id = crypto.randomUUID()
    const attempt = () => void action.run(async () => {
      let receipt: Receipt
      try {
        receipt = await send(id)
      } catch (err) {
        if (!(err instanceof ApiError) || err.status === 0 || err.status >= 500 || err.status < 400) {
          retry.value = attempt
          action.error.value = '未能确认办理结果，请重试原提交或核对最新记录。'
          return
        }
        retry.value = null
        if (err.status === 409) conflict.value = err.message
        throw err
      }
      retry.value = null
      saved(receipt)
    })
    attempt()
  }
  return { ...action, submit, retry, conflict }
}

export function shanghai(value?: string) {
  if (!value) return '—'
  const utc = Date.parse(value)
  return Number.isFinite(utc) ? new Date(utc + 8 * 3600000).toISOString().slice(0, 19).replace('T', ' ') : '—'
}
