export interface Sku {
  id: number
  code: string
  name: string
  safetyStock: number
  availableQuantity: number | null
}

export interface Suggestion {
  sku: Sku
  asOf: string
  horizonDays: number
  status: 'READY' | 'INSUFFICIENT_SALES'
  validSalesDays: number
  expectedDemand: number | null
  inboundWithinHorizon: number
  suggestedQuantity: number | null
  firstStockoutDate: string | null
  sales: { salesDate: string; unitsSold: number; stockoutAt: string | null }[]
  inbound: { reference: string; expectedDate: string; quantity: number }[]
  projection: { date: string; expectedDemand: number; expectedInbound: number; projectedClosingStock: number }[]
}

export interface Order {
  id: string
  status: 'DRAFT' | 'CONFIRMED'
  suggestion: Suggestion
  confirmedQuantity: number | null
  confirmedBy: string | null
  createdAt: string
  confirmedAt: string | null
}

export interface OrderSummary {
  id: string
  skuId: number
  skuName: string
  status: Order['status']
  confirmedQuantity: number | null
  confirmedBy: string | null
  createdAt: string
}

export interface AssistantReply {
  answer: string
  calledTools: string[]
  suggestion: Suggestion | null
}

export interface WarehouseStatus {
  status: 'NOT_REQUESTED' | 'PENDING' | 'READY'
}

export class ApiError extends Error {
  constructor(readonly status: number, message: string, readonly currentSuggestion?: Suggestion) {
    super(message)
  }
}

export async function request<T>(path: string, options?: RequestInit): Promise<T> {
  let response: Response
  try {
    response = await fetch('/api' + path, options)
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') throw error
    throw new Error('无法连接补货服务，请稍后重试。')
  }
  const json = (response.headers.get('content-type') ?? '').includes('json')
  if (!response.ok) {
    const problem = json ? await response.json() : {}
    throw new ApiError(response.status, problem.detail ?? '服务暂时无法完成此操作，请稍后重试。', problem.currentSuggestion)
  }
  if (!json) throw new Error('补货服务未返回有效数据。')
  return response.json() as Promise<T>
}

export function post<T>(path: string, body: object) {
  return request<T>(path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
}

export function errorMessage(error: unknown) {
  return error instanceof Error ? error.message : '操作失败，请稍后重试。'
}

export function shortDate(value: string) {
  return Number(value.slice(5, 7)) + '月' + Number(value.slice(8, 10)) + '日'
}
