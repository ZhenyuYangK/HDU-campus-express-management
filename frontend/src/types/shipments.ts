import type { Company } from './accounts'

export const shipmentStatuses = {
  PENDING_ACCEPTANCE: '待受理',
  ACCEPTED: '已受理',
  DISPATCHED: '已寄出',
  CANCELLED: '已取消',
} as const

export const cancelMethods = {
  STUDENT_CANCEL: '学生自主取消',
  STAFF_CANCEL: '工作人员取消',
} as const

export const correctionTypes = {
  FIELD_EDIT: '字段更正',
  APPEND_NOTE: '追加说明',
} as const

export const shipmentFieldLabels = {
  sender_name: '寄件人姓名',
  sender_phone: '寄件人手机号',
  recipient_name: '收件人姓名',
  recipient_phone: '收件人手机号',
  recipient_address: '收件详细地址',
  item_description: '物品说明',
} as const

export type ShipmentStatus = keyof typeof shipmentStatuses
export type CancelMethod = keyof typeof cancelMethods
export type CorrectionType = keyof typeof correctionTypes
export type ShipmentEditableField = keyof typeof shipmentFieldLabels

export interface ShipmentOptions {
  companies: Company[]
}

export interface ShipmentCorrectionItem {
  fieldCode: ShipmentEditableField
  oldValue: string
  newValue: string
}

export interface ShipmentCorrectionRecord {
  correctionId: string
  correctionType: CorrectionType
  statusAtCorrection: ShipmentStatus
  correctionReason: string
  correctionNote: string | null
  correctedBy: string
  correctedAt: string
  items?: ShipmentCorrectionItem[] | null
}

export interface ShipmentSummary {
  applicationNo: string
  applicantAccountNo: string
  shipmentStatus: ShipmentStatus
  senderName: string
  senderPhone: string
  recipientName: string
  recipientPhone: string
  itemDescription: string
  submittedAt: string
  companyId: string | null
  companyName: string | null
  trackingNo: string | null
  dispatchedAt: string | null
  cancelMethod: CancelMethod | null
  cancelledAt: string | null
}

export interface ShipmentDetail {
  applicationNo: string
  applicantAccountNo: string
  shipmentStatus: ShipmentStatus
  senderName: string
  senderPhone: string
  recipientName: string
  recipientPhone: string
  recipientAddress: string | null
  itemDescription: string
  submittedAt: string
  acceptedBy: string | null
  acceptedAt: string | null
  companyId: string | null
  companyName: string | null
  trackingNo: string | null
  dispatchedBy: string | null
  dispatchedAt: string | null
  cancelMethod: CancelMethod | null
  cancelledBy: string | null
  cancelledAt: string | null
  cancelReason: string | null
  corrections: ShipmentCorrectionRecord[]
}

export interface ShipmentPage {
  items: ShipmentSummary[]
  page: number
  size: number
  total: number
}

export interface ShipmentFilters {
  shipmentStatus?: string
  submittedFrom?: string
  submittedTo?: string
  keyword?: string
}

export interface ShipmentSubmitInput {
  submitToken: string
  senderName: string
  senderPhone: string
  recipientName: string
  recipientPhone: string
  recipientAddress: string
  itemDescription: string
}

export interface ShipmentDispatchInput {
  companyId: string
  trackingNo: string
  verified: boolean
}

export interface ShipmentCorrectionInput {
  correctionType: CorrectionType
  correctionReason: string
  correctionNote?: string | null
  senderName?: string | null
  senderPhone?: string | null
  recipientName?: string | null
  recipientPhone?: string | null
  recipientAddress?: string | null
  itemDescription?: string | null
}
