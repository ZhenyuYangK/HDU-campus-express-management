interface FieldError {
  field: string
  message: string
}

interface Envelope<T> {
  code: string
  message: string
  data: T
  requestId: string
  errors?: FieldError[]
}

export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
    readonly fields: Record<string, string> = {},
    readonly requestId?: string,
  ) {
    super(message)
  }
}

export async function request<T>(path: string, method = 'GET', body?: unknown, extraHeaders = {}): Promise<T> {
  const base = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api/v1'
  let response: Response
  try {
    response = await fetch(base.replace(/\/$/, '') + path, {
      method,
      credentials: 'include',
      cache: 'no-store',
      headers: {
        Accept: 'application/json',
        ...(body === undefined ? {} : { 'Content-Type': 'application/json' }),
        ...extraHeaders,
      },
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch {
    throw new ApiError(0, '暂时无法连接校园驿站，请重试')
  }
  const payload: Envelope<T> | null = await response.json().catch(() => null)
  if (payload === null) throw new ApiError(response.status, '服务暂不可用，请重试')
  if (!response.ok || payload.code !== 'OK') {
    if (response.status === 401 && path !== '/sessions') window.dispatchEvent(new Event('session-expired'))
    throw new ApiError(response.status, payload.message, Object.fromEntries(
      (payload.errors || []).map(({ field, message }) => [field, message]),
    ), payload.requestId)
  }
  return payload.data
}
