import { request } from './http'
import type {
  ShipmentCorrectionInput,
  ShipmentDetail,
  ShipmentDispatchInput,
  ShipmentFilters,
  ShipmentOptions,
  ShipmentPage,
  ShipmentSubmitInput,
} from '../types/shipments'

function query(params: Record<string, string | number | undefined>) {
  const sp = new URLSearchParams()
  for (const [k, v] of Object.entries(params)) {
    if (v !== undefined && v !== '') sp.set(k, String(v))
  }
  const text = sp.toString()
  return text ? `?${text}` : ''
}

export const shipmentsApi = {
  options: () => request<ShipmentOptions>('/shipments/options'),
  list: (page = 1, filters: ShipmentFilters = {}, size = 20) =>
    request<ShipmentPage>('/shipments' + query({
      page,
      size,
      shipmentStatus: filters.shipmentStatus,
      submittedFrom: filters.submittedFrom,
      submittedTo: filters.submittedTo,
      keyword: filters.keyword,
    })),
  detail: (applicationNo: string) =>
    request<ShipmentDetail>(`/shipments/${encodeURIComponent(applicationNo)}`),
  submit: (payload: ShipmentSubmitInput) =>
    request<ShipmentDetail>('/shipments', 'POST', payload),
  accept: (applicationNo: string, verified: boolean) =>
    request<ShipmentDetail>(`/shipments/${encodeURIComponent(applicationNo)}/acceptance`, 'POST', { verified }),
  dispatch: (applicationNo: string, payload: ShipmentDispatchInput) =>
    request<ShipmentDetail>(`/shipments/${encodeURIComponent(applicationNo)}/dispatch`, 'POST', payload),
  cancel: (applicationNo: string, cancelReason?: string) =>
    request<ShipmentDetail>(
      `/shipments/${encodeURIComponent(applicationNo)}/cancellation`,
      'POST',
      cancelReason === undefined ? {} : { cancelReason },
    ),
  correct: (applicationNo: string, payload: ShipmentCorrectionInput) =>
    request<ShipmentDetail>(`/shipments/${encodeURIComponent(applicationNo)}/corrections`, 'POST', payload),
}
