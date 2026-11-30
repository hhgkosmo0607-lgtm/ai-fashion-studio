import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { GenerationView } from '../../api/client'
import { GenerationProgressPage } from './GenerationProgressPage'

const asset = { id: 'a1', kind: 'OUTFIT', status: 'SELECTED', autoVerdict: 'PASS', stale: false }

const reviewed: GenerationView = {
  lookbookId: 'l1', lookbookStatus: 'REVIEW', activeJobs: 0,
  models: [{ id: 'm1', slot: 'PRIMARY', status: 'APPROVED', selectedAssetId: 'c1', candidates: [{ ...asset, id: 'c1', kind: 'MODEL_REFERENCE' }] }],
  looks: [{ outfitId: 'o1', position: 1, titleKo: '룩 1', assets: [asset] }],
  cover: [{ ...asset, id: 'cv', kind: 'COVER' }],
}

/** Serves the page; every request is recorded so a test can say what was never sent. */
function serve(view: GenerationView | number) {
  const calls: { url: string; method: string }[] = []
  vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
    calls.push({ url, method: init?.method ?? 'GET' })
    return typeof view === 'number'
      ? new Response(JSON.stringify({ code: 'BROKEN', detail: 'no' }), { status: view })
      : new Response(JSON.stringify(view), { status: 200 })
  }))
  return calls
}

function show() {
  render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <MemoryRouter initialEntries={['/lookbooks/l1/generation']}>
      <Routes><Route path="/lookbooks/:id/generation" element={<GenerationProgressPage />} /></Routes>
    </MemoryRouter>
  </QueryClientProvider>)
}

afterEach(() => { cleanup(); vi.unstubAllGlobals() })

describe('GenerationProgressPage', () => {
  it('makes nothing when the note prompt is cancelled', async () => {
    const calls = serve(reviewed)
    vi.stubGlobal('prompt', vi.fn(() => null))
    show()
    fireEvent.click(await screen.findByRole('button', { name: '다시 만들기' }))
    expect(calls.filter((c) => c.method === 'POST')).toEqual([])
  })

  it('asks for another take once, with the note', async () => {
    const calls = serve(reviewed)
    vi.stubGlobal('prompt', vi.fn(() => '손을 주머니에'))
    show()
    fireEvent.click(await screen.findByRole('button', { name: '다시 만들기' }))
    await waitFor(() => expect(calls.filter((c) => c.method === 'POST').map((c) => c.url)).toEqual(['/api/v1/lookbooks/l1/outfits/o1/regenerate']))
  })

  it('offers no paid button while it does not know what is there', async () => {
    serve(500)
    show()
    expect(await screen.findByRole('button', { name: '다시 불러오기' })).toBeTruthy()
    expect(screen.queryByRole('button', { name: '모델 후보 만들기' })).toBeNull()
  })

  it('says so and offers a retry when the model candidates could not be made', async () => {
    serve({ ...reviewed, lookbookStatus: 'OUTFITS_APPROVED', looks: [], cover: [], models: [{ id: 'm1', slot: 'PRIMARY', status: 'GENERATING', candidates: [] }] })
    show()
    expect(await screen.findByText('모델 후보를 만들지 못했어요.')).toBeTruthy()
    expect(screen.queryByText('모델 후보를 만드는 중', { exact: false })).toBeNull()
  })

  it('keeps waiting while a job is still on its way', async () => {
    serve({ ...reviewed, lookbookStatus: 'OUTFITS_APPROVED', activeJobs: 2, looks: [], cover: [], models: [{ id: 'm1', slot: 'PRIMARY', status: 'GENERATING', candidates: [] }] })
    show()
    expect(await screen.findByText('모델 후보를 만드는 중', { exact: false })).toBeTruthy()
    expect(screen.queryByText('모델 후보를 만들지 못했어요.')).toBeNull()
  })

  it('offers to make what is missing after a failed cover', async () => {
    const calls = serve({ ...reviewed, cover: [] })
    show()
    fireEvent.click(await screen.findByRole('button', { name: '빠진 이미지 다시 만들기' }))
    await waitFor(() => expect(calls.some((c) => c.method === 'POST' && c.url === '/api/v1/lookbooks/l1/looks')).toBe(true))
  })
})
