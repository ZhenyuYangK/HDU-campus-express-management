import { ref } from 'vue'
import { ApiError } from '../api/http'

export function useAction() {
  const busy = ref(false)
  const error = ref('')
  const fields = ref<Record<string, string>>({})
  const notice = ref('')

  function clear() {
    error.value = ''
    notice.value = ''
    fields.value = {}
  }

  async function run(callback: () => Promise<void>) {
    if (busy.value) return
    clear()
    busy.value = true
    try {
      await callback()
    } catch (failure: unknown) {
      if (failure instanceof ApiError && Object.keys(failure.fields).length) {
        fields.value = failure.fields
      } else {
        error.value = failure instanceof ApiError ? failure.message : '操作失败，请重试'
      }
    } finally {
      busy.value = false
    }
  }

  return { busy, error, fields, notice, clear, run }
}
