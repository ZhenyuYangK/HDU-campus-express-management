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

export type StatisticIndicatorCode =
  | 'PERIOD_INBOUND'
  | 'PERIOD_PICKUP'
  | 'CURRENT_PENDING_PICKUP'
  | 'PERIOD_DISPATCH'
  | 'PERIOD_EFFECTIVE_REFUSAL'
  | 'PERIOD_RETURN_COMPLETED'
  | 'PERIOD_SHIPMENT_CANCEL'

export const indicatorGuide: Record<
  StatisticIndicatorCode,
  { source: string; timeField: string; summary: string }
> = {
  PERIOD_INBOUND: {
    source: 'REQ-002入库记录',
    timeField: '到站时间',
    summary: '含待关联，不按当前状态排除已取走',
  },
  PERIOD_PICKUP: {
    source: 'REQ-003取件记录',
    timeField: '取件完成时间',
    summary: '只计核验通过并出库，失败核验不计',
  },
  CURRENT_PENDING_PICKUP: {
    source: 'REQ-002在库记录',
    timeField: '查询时刻',
    summary: '含待关联，排除拒收与退件，不按期间筛选',
  },
  PERIOD_DISPATCH: {
    source: 'REQ-004寄件申请',
    timeField: '寄出完成时间',
    summary: '不以提交或受理时间替代',
  },
  PERIOD_EFFECTIVE_REFUSAL: {
    source: 'REQ-003拒收申请',
    timeField: '拒收提交时间',
    summary: '已撤回或更正终止不计，已完成退件仍计入',
  },
  PERIOD_RETURN_COMPLETED: {
    source: 'REQ-002退件记录',
    timeField: '退件完成时间',
    summary: '含学生拒收与人工异常退件',
  },
  PERIOD_SHIPMENT_CANCEL: {
    source: 'REQ-004寄件申请',
    timeField: '取消完成时间',
    summary: '学生自主取消与工作人员取消均计入',
  },
}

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
  trackingNo: string | null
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
  generatedAt: string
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
