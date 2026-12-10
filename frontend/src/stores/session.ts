import { ref } from 'vue'
import { ApiError } from '../api/http'
import { api } from '../api/req001'
import type { CurrentAccount } from '../types/accounts'

export const account = ref<CurrentAccount | null>(null)
export const sessionNotice = ref('')
let loaded: Promise<void> | undefined

export function loadSession() {
  loaded ??= api.current().then((current) => {
    account.value = current
  }).catch((failure: ApiError) => {
    if (failure.status !== 401) sessionNotice.value = failure.message
  })
  return loaded
}
