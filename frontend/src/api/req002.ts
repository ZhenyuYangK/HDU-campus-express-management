import { request } from './http'
import type { Candidate, Correction, Detail, Filters, Lookup, Page, Parcel, Receipt, Registration, StartReturn } from '../types/inbounds'

function query(params: Filters & { page: number; size: number }) {
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value !== '' && value != null) search.set(key, String(value))
  }
  return search.toString()
}

const inbound = (no: string) => '/inbounds/' + encodeURIComponent(no)
const returned = (no: string) => '/returns/' + encodeURIComponent(no)
const post = (path: string, submissionId: string, body: object) =>
  request<Receipt>(path, 'POST', { ...body, submissionId })

export const parcels = {
  options: () => request<Lookup>('/inbounds/options'),
  check: (companyId: string, trackingNo: string) =>
    request<{ open?: Parcel; lastClosed?: Parcel }>('/inbounds/check?' + new URLSearchParams({ companyId, trackingNo })),
  register: (id: string, form: Registration) => post('/inbounds', id, form),
  confirm: (id: string, row: Parcel, isDuplicate: boolean) =>
    post(inbound(row.inboundNo) + '/duplicate-confirmations', id,
      { companyId: row.companyId, trackingNo: row.trackingNo, isDuplicate }),
  list: (filters: Filters, page = 1, size = 20) =>
    request<Page>('/inbounds?' + query({ ...filters, page, size })),
  detail: (no: string) => request<Detail>(inbound(no)),
  preview: (no: string, body: { studentNo: string } | { receiverPhone: string }) =>
    request<Candidate>(inbound(no) + '/candidate', 'POST', body),
  link: (id: string, row: Parcel, studentNo: string) =>
    post(inbound(row.inboundNo) + '/link', id, { studentNo, confirmed: true, version: row.version }),
  start: (id: string, no: string, form: StartReturn, requestNo?: string) =>
    post(inbound(no) + (requestNo ? '/refusals/' + encodeURIComponent(requestNo) : '') + '/returns', id, form),
  finish: (id: string, returnNo: string, version: number) =>
    post(returned(returnNo) + '/completion', id, { version, handedOver: true }),
  correct: (id: string, no: string, isReturn: boolean, form: Correction) =>
    post((isReturn ? returned(no) : inbound(no)) + '/corrections', id, form),
}
