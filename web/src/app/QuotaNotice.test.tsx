import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { QuotaNotice } from './QuotaNotice'

function serve(status: number, body: unknown) {
  vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify(body), { status })))
  render(<QueryClientProvider client={new QueryClient()}><QuotaNotice /><p>화면</p></QueryClientProvider>)
}

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('QuotaNotice', () => {
  it('says nothing while no job waits', async () => {
    serve(200, { jobs: 0, nextCheckAt: null })
    await screen.findByText('화면')
    await new Promise((r) => setTimeout(r, 20))
    expect(screen.queryByRole('status')).toBeNull()
  })

  it('counts the waiting jobs and says when they are tried again', async () => {
    serve(200, { jobs: 2, nextCheckAt: '2026-11-27T10:30:00Z' })
    const notice = await screen.findByRole('status')
    expect(notice.textContent).toContain('기다리는 작업 2개')
    expect(notice.textContent).toMatch(/\d{2}:\d{2}에 다시 시도해요/)
  })

  it('draws nothing when the read fails', async () => {
    serve(500, {})
    await new Promise((r) => setTimeout(r, 20))
    expect(screen.queryByRole('status')).toBeNull()
    expect(screen.getByText('화면')).toBeTruthy()
  })
})
