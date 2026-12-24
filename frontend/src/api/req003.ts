import { request } from './http'
import type { statuses, refusalStatuses } from '../types/inbounds'

export interface Parcel {
  inboundNo: string
  companyName: string
  trackingNo: string
  status: keyof typeof statuses
  arrivedAt: string
  version: number
}

export interface Detail extends Parcel {
  locationCode?: string
  maskedName: string
  pickupCode?: string
  pickedUpAt?: string
  requestNo?: string
  refusalStatus?: keyof typeof refusalStatuses
  reason?: string
  requestedAt?: string
  withdrawnAt?: string
  startedAt?: string
  completedAt?: string
  returnNo?: string
  previousRequests: {
    requestNo: string; requestedAt: string; status: keyof typeof refusalStatuses
    withdrawnAt?: string; reason?: string
  }[]
}

const base = '/student/parcels'
export const student = {
  list(page: number, status: string) {
    return request<{ items: Parcel[]; page: number; size: number; total: number }>(
      base + '?page=' + page + (status ? '&status=' + status : ''))
  },
  detail(no: string) { return request<Detail>(base + '/' + no) },
  direct(submissionId: string, pickupCode: string, phoneSuffix: string) {
    return request<Detail>('/student/pickups', 'POST', { submissionId, pickupCode, phoneSuffix })
  },
  pickup(p: Detail, pickupCode: string, phoneSuffix: string) {
    return request<Detail>(base + '/' + p.inboundNo + '/pickup', 'POST', { version: p.version, pickupCode, phoneSuffix })
  },
  refuse(p: Detail, reason: string) {
    return request<Detail>(base + '/' + p.inboundNo + '/refusals', 'POST', { version: p.version, reason })
  },
  withdraw(p: Detail) {
    return request<Detail>(base + '/' + p.inboundNo + '/refusals/' + p.requestNo + '/withdraw', 'POST', { version: p.version })
  },
}
