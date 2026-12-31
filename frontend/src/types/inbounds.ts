import type { Company } from './accounts'

export const statuses = {
  PENDING_PICKUP: '待取件', REFUSED_PENDING_RETURN: '拒收待退件',
  RETURNING: '退件中', PICKED_UP: '已取件', RETURNED: '已退件',
}
export const refusalStatuses = {
  PENDING_RETURN: '待退件', RETURNING: '退件中', RETURNED: '已退件',
  WITHDRAWN: '已撤回', ENDED_BY_CORRECTION: '因归属更正终止',
}
export const reasons = ['包装破损', '面单信息不全或污损', '错分错投', '违禁品或无法投递', '其他']
export const destinations = ['退回原快递公司', '退回寄件人']
export const fieldLabels = {
  receiverName: '收件人姓名', receiverPhone: '收件手机号', trackingNo: '运单号', locationCode: '存放位置',
  returnReason: '退件原因', reasonDetail: '原因说明', returnDestination: '退件去向',
}

export type Status = keyof typeof statuses
export type EditField = keyof typeof fieldLabels
export type Mode = 'detail' | 'link' | 'start' | 'finish' | 'correct'
export type Target = { no: string; mode: Mode; version?: number }
export type Lookup = { companies: Company[]; locations: string[] }
export type Registration = {
  companyId: string; trackingNo: string; receiverName: string; receiverPhone: string; locationCode: string
  previousInboundNo?: string; sameParcel?: true
}
export type ReturnInfo = {
  returnNo: string; returnSource: '人工异常' | '学生拒收'; returnReason: string
  reasonDetail?: string; returnDestination: string; refusalRequestNo?: string
  startedAt: string; startedBy: string; completedAt?: string; completedBy?: string
}
export interface Parcel extends Omit<Registration, 'previousInboundNo' | 'sameParcel'> {
  inboundNo: string
  companyName: string
  packageStatus: Status
  linkStatus: '待关联' | '已关联'
  arrivedAt: string
  version: number
  returnInfo?: ReturnInfo
}
export interface Detail {
  record: Parcel
  operator: string
  pickupCode?: string
  previousInboundNo?: string
  studentNo?: string
  linkMethod?: string
  linkedAt?: string
  linkedBy?: string
  linkHistory?: {
    method: '自动匹配' | '人工补关联'
    linkStatus: Parcel['linkStatus']
    operator: string
    eventTime: string
  }[]
  pickedUpAt?: string
  studentHistoryAvailable: boolean
  refusals?: {
    requestNo: string; status: keyof typeof refusalStatuses; requestedAt: string; withdrawnAt?: string; reason?: string
  }[]
  corrections: {
    targetNo: string; operator: string; correctedAt: string; field?: EditField
    reason?: string; note?: string; beforeValue?: string; afterValue?: string
    previousAccountId?: string; newAccountId?: string
  }[]
}
export type Page = { items: Parcel[]; page: number; size: number; total: number }
export type Candidate = { matched: boolean; accountId?: string; maskedName?: string; maskedBoundPhone?: string; version: number }
export type Receipt = Pick<Parcel, 'inboundNo' | 'version' | 'packageStatus' | 'linkStatus'> & {
  returnNo?: string; pickupCode?: string; locationCode?: string; changed: boolean; eventTime: string
}
export type Correction = { reason: string; version: number } & (
  { field: EditField; value: string; expectedAccountId?: string } | { note: string }
)
export type StartReturn = { version: number; returnReason: string; returnDestination: string; reasonDetail?: string }
export type Filters = {
  keyword?: string; packageStatus?: string; linkStatus?: string; pendingOnly?: boolean
  startDate?: string; endDate?: string; timeField?: string; returnSource?: string
}
