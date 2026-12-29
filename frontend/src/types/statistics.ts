export const statisticTypes = {
  PERIOD: '期间发生量',
  POINT: '当前时点量',
} as const

export const statisticEventLabels = {
  INBOUND: '入库',
  PICKUP_COMPLETED: '取件完成',
  PENDING_PICKUP: '待取',
  DISPATCHED: '寄出完成',
  REFUSAL_SUBMITTED: '拒收提交',
  RETURN_COMPLETED: '退件完成',
  CANCELLED: '寄件取消',
} as const

export const statisticStatusLabels = {
  PENDING_PICKUP: '待取',
  REFUSED_PENDING_RETURN: '拒收待退件',
  RETURNING: '退件中',
  PICKED_UP: '已取件',
  RETURNED: '已退件',
  PENDING_RETURN: '待退件',
  WITHDRAWN: '已撤回',
  ENDED_BY_CORRECTION: '更正终止',
  PENDING_ACCEPTANCE: '待受理',
  ACCEPTED: '已受理',
  DISPATCHED: '已寄出',
  CANCELLED: '已取消',
} as const

export type StatisticType = keyof typeof statisticTypes

export interface StatisticPeriod {
  from: string
  to: string
}

export interface StatisticIndicator {
  code: string
  name: string
  type: StatisticType
  unit: string
  caliberText: string
  sortNo: number
}

export interface StatisticResult {
  indicator: StatisticIndicator
  value: number | null
  available: boolean
  failedSource: string | null
}

export interface StatisticSummary {
  period: StatisticPeriod
  queriedAt: string
  generatedAt: string
  complete: boolean
  failedSources: string[]
  indicators: StatisticResult[]
}

export interface StatisticDetailItem {
  recordNo: string
  eventType: keyof typeof statisticEventLabels
  eventTime: string | null
  status: string
  companyId: string | null
  companyName: string | null
}

export interface StatisticDetail {
  indicator: StatisticIndicator
  period: StatisticPeriod
  queriedAt: string
  items: StatisticDetailItem[]
  page: number
  size: number
  total: number
}

export interface StatisticReconciliationInput {
  indicatorCode: string
  from: string
  to: string
  actualValue: number
}

export interface StatisticReconciliation {
  indicator: StatisticIndicator
  period: StatisticPeriod
  queriedAt: string
  generatedAt: string
  complete: boolean
  failedSources: string[]
  systemValue: number | null
  actualValue: number
  difference: number | null
}
