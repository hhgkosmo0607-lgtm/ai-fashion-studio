import { ERROR_KO, manuscriptProblems } from './errors'
import type { components } from './schema'

type S = components['schemas']
export type JobView = S['JobView']
export type CostSummary = S['CostSummary']
export type GarmentView = S['GarmentView']
export type UploadResponse = S['UploadResponse']
export type AnalysisView = S['AnalysisView']
export type GarmentAttributes = S['GarmentAttributes']
export type ColorSpec = S['ColorSpec']
export type LookbookView = S['LookbookView']
export type StylingView = S['StylingView']
export type OutfitView = S['OutfitView']
export type PresetView = S['PresetView']
export type GenerationView = S['GenerationView']
export type AssetView = S['AssetView']
export type SlideView = S['SlideView']
export type ExportView = S['ExportView']
export type SizeChartView = S['SizeChartView']

export class ApiError extends Error {
  readonly status: number
  readonly code: string | undefined

  constructor(status: number, code: string | undefined, message: string) {
    super(message)
    this.status = status
    this.code = code
  }
}

export async function api<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(`/api/v1${path}`, {
    ...init,
    headers: { Accept: 'application/json', ...init?.headers },
    credentials: 'same-origin',
  })
  if (!res.ok) {
    const problem = await res.json().catch(() => ({}))
    throw new ApiError(res.status, problem.code, problem.detail ?? res.statusText)
  }
  return res.json() as Promise<T>
}

/** For a read the server may not be able to answer: any status but 200 (204 included) is null instead of an error. */
export async function apiOrNull<T>(path: string): Promise<T | null> {
  const res = await fetch(`/api/v1${path}`, { credentials: 'same-origin' })
  return res.status === 200 ? (res.json() as Promise<T>) : null
}

export function postJson<T>(path: string, body: unknown, method = 'POST'): Promise<T> {
  return api<T>(path, { method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) })
}

export function uploadGarment(file: File, ownership: 'OWNED' | 'WISHLIST', displayName?: string) {
  const form = new FormData()
  form.append('file', file)
  const params = new URLSearchParams({ ownership })
  if (displayName) params.set('displayName', displayName)
  return api<UploadResponse>(`/garments?${params}`, { method: 'POST', body: form })
}

export function uploadSizeChart(garmentId: string, file: File, ownedSize?: string) {
  const form = new FormData()
  form.append('file', file)
  if (ownedSize) form.append('ownedSize', ownedSize)
  return api<SizeChartView>(`/garments/${garmentId}/size-chart`, { method: 'POST', body: form })
}

export const imageUrl = (imageId: string | undefined) => (imageId ? `/api/v1/images/${imageId}` : undefined)
export const assetUrl = (assetId: string | undefined) => (assetId ? `/api/v1/assets/${assetId}/image` : undefined)

/** Messages the phone shows for error codes the server sends (RFC 9457 `code`). */
export function errorText(error: unknown): string {
  if (error instanceof ApiError) {
    const text = error.code ? ERROR_KO[error.code] : undefined
    if (error.code === 'EXPLAINER_INVALID_MANUSCRIPT' && error.message) {
      return `${text} ${manuscriptProblems(error.message)}`
    }
    if (error.code === 'WARDROBE_INSUFFICIENT' && error.message.includes('add: ')) {
      return `${text} 추가할 종류: ${error.message.split('add: ')[1]}`
    }
    return text ?? error.message
  }
  return '서버에 연결할 수 없어요. Mac이 켜져 있는지, Tailscale이 연결됐는지 확인해 주세요.'
}
