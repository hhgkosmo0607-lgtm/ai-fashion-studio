import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ExplainerPage } from './ExplainerPage'
import type { ExplainerView } from './types'

const manuscript = {
  topic: '직조', titleKo: '직조 이야기', titleEn: 'Weaves',
  slides: [{ id: 'slide1', position: 1, kind: 'DEFINITION', title: '직조란?',
    sentences: [{ id: 'claim-1', text: '실을 엮습니다.', kind: 'FACT' }],
    diagram: { kind: 'NONE', columns: [], rows: [], steps: [] },
  }],
}

const explainer = (status = 'REVIEW', pending = ['claim-1']): ExplainerView => ({
  id: 'e1', status, topic: '직조', manuscript,
  findings: { 'claim-1': { verdict: 'CHECK', reason: '근거 확인', suggestedCorrection: '조건 추가' } },
  decisions: {}, pending, stale: false, version: 1, updatedAt: '2026-11-11T00:00:00Z',
})

function serve(initial: ExplainerView) {
  let current = initial
  const calls: { url: string; body?: string }[] = []
  vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
    const body = typeof init?.body === 'string' ? init.body : undefined
    calls.push({ url, body })
    if (url.endsWith('/decisions')) current = { ...current, pending: [], decisions: { 'claim-1': { textHash: 'hash', choice: 'KEEP_CONFIRMED' } } }
    if (url.endsWith('/manuscript')) current = { ...current, manuscript: JSON.parse(body!) }
    if (url.endsWith('/accept')) current = { ...current, images: current.images?.map((i) => ({ ...i, status: 'ACCEPTED' })) }
    return new Response(JSON.stringify(current), { status: 200 })
  }))
  return calls
}

function show() {
  render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <MemoryRouter initialEntries={['/explainers/e1']}>
      <Routes><Route path="/explainers/:id" element={<ExplainerPage />} /></Routes>
    </MemoryRouter>
  </QueryClientProvider>)
}

afterEach(() => { cleanup(); vi.unstubAllGlobals() })

describe('ExplainerPage', () => {
  it('confirms a CHECK item and enables completion when none remain', async () => {
    const calls = serve(explainer())
    show()
    fireEvent.click(await screen.findByRole('button', { name: '그대로 두기' }))
    await waitFor(() => expect(calls.some((c) => c.url.endsWith('/decisions'))).toBe(true))
    expect(JSON.parse(calls.find((c) => c.url.endsWith('/decisions'))!.body!)).toEqual({ itemId: 'claim-1', choice: 'KEEP_CONFIRMED' })
    expect(await screen.findByText('확인할 것이 없어요', { exact: false })).toBeTruthy()
    expect((screen.getByRole('button', { name: '이대로 완성' }) as HTMLButtonElement).disabled).toBe(false)
  })

  it('sends the full manuscript with an edited sentence', async () => {
    const calls = serve(explainer('REVIEW', []))
    show()
    fireEvent.click(await screen.findByRole('button', { name: 'claim-1 고치기' }))
    fireEvent.change(screen.getByLabelText('claim-1 고치기'), { target: { value: '날실과 씨실을 엮습니다.' } })
    fireEvent.click(screen.getByRole('button', { name: '저장' }))
    await waitFor(() => expect(calls.some((c) => c.url.endsWith('/manuscript'))).toBe(true))
    const body = JSON.parse(calls.find((c) => c.url.endsWith('/manuscript'))!.body!)
    expect(body.slides[0].sentences[0].text).toBe('날실과 씨실을 엮습니다.')
    expect(body.slides[0].title).toBe('직조란?')
  })

  it('applies the suggested correction and resolves the item', async () => {
    const calls = serve(explainer())
    show()
    fireEvent.click(await screen.findByRole('button', { name: '제안 적용' }))
    await waitFor(() => expect(calls.some((c) => c.url.endsWith('/decisions'))).toBe(true))
    expect(JSON.parse(calls.find((c) => c.url.endsWith('/manuscript'))!.body!).slides[0].sentences[0].text).toBe('조건 추가')
    expect(JSON.parse(calls.find((c) => c.url.endsWith('/decisions'))!.body!)).toEqual({ itemId: 'claim-1', choice: 'EDIT' })
  })

  it('accepts a ready photo and shows how many retries remain', async () => {
    const photoSlide = { id: 'photo1', position: 2, kind: 'PHOTO', title: '실제 원단', sentences: [],
      diagram: { kind: 'NONE', columns: [], rows: [], steps: [] }, photo: { purpose: 'TEXTURE', briefEn: 'macro twill' } }
    const calls = serve({ ...explainer('REVIEW', []), manuscript: { ...manuscript, slides: [...manuscript.slides, photoSlide] },
      images: [{ slideId: 'photo1', imageId: 'img1', status: 'READY', attempt: 1 }] })
    show()
    expect(await screen.findByAltText('실제 원단 사진 미리보기')).toBeTruthy()
    expect(screen.getByRole('button', { name: '다시 만들기 (남은 2번)' })).toBeTruthy()
    // the same photo appears in the gallery on top and under its slide
    expect(screen.getByRole('button', { name: '1장 모두 쓰기' })).toBeTruthy()
    fireEvent.click(screen.getAllByRole('button', { name: '쓰기' })[0])
    await waitFor(() => expect(calls.some((c) => c.url.endsWith('/explainers/e1/images/img1/accept'))).toBe(true))
  })

  it('shows writing progress', async () => {
    serve(explainer('WRITING', []))
    show()
    expect(await screen.findByText('원고를 쓰는 중 (1–2분)')).toBeTruthy()
  })
})
