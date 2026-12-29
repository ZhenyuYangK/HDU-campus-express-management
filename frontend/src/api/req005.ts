import { request } from './http'
import type {
  StatisticDetail,
  StatisticReconciliation,
  StatisticReconciliationInput,
  StatisticSummary,
} from '../types/statistics'

function query(params: Record<string, string | number | undefined>) {
  const sp = new URLSearchParams()
  for (const [k, v] of Object.entries(params)) {
    if (v !== undefined && v !== '') sp.set(k, String(v))
  }
  const text = sp.toString()
  return text ? `?${text}` : ''
}

export const statisticsApi = {
  summary: (from: string, to: string) =>
    request<StatisticSummary>('/statistics' + query({ from, to })),
  detail: (indicator: string, from: string, to: string, page: number, size = 20) =>
    request<StatisticDetail>('/statistics/details' + query({ indicator, from, to, page, size })),
  check: (input: StatisticReconciliationInput) =>
    request<StatisticReconciliation>('/statistics/reconciliation-checks', 'POST', input),
}
