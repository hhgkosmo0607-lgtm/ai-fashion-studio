import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { SizeChartPanel } from './SizeChartPanel'

const chart = (status: string, extra: object = {}) => ({
  id: 'c1', garmentId: 'g1', status, ownedSize: 'M', warnings: [], userEdited: false,
  rows: [
    { label: 'S', cm: { LENGTH: 68, CHEST: 52 } },
    { label: 'M', cm: { LENGTH: 70, CHEST: 54.5 } },
  ],
  ...extra,
})

function serve(responses: Record<string, unknown>) {
  const calls: { url: string; body?: string }[] = []
  vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
    calls.push({ url, body: typeof init?.body === 'string' ? init.body : undefined })
    const key = Object.keys(responses).find((k) => url.endsWith(k))
    if (!key) return new Response(JSON.stringify({ code: 'NOT_FOUND' }), { status: 404 })
    return new Response(JSON.stringify(responses[key]), { status: 200 })
  }))
  return calls
}

const show = () =>
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <SizeChartPanel garmentId="g1" />
    </QueryClientProvider>,
  )

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('SizeChartPanel', () => {
  it('offers an upload when the garment has no chart yet', async () => {
    serve({})
    show()
    expect(await screen.findByText('+ 사이즈표 캡처 올리기')).toBeTruthy()
  })

  it('shows the saved size and table', async () => {
    serve({ '/garments/g1/size-chart': chart('CONFIRMED') })
    show()
    expect(await screen.findByText('M 사이즈로 저장됨')).toBeTruthy()
    expect(screen.getByText('54.5')).toBeTruthy()
    expect(screen.getByText('총장')).toBeTruthy()
  })

  it('lets the user fix a flagged number, pick the size and save it', async () => {
    const calls = serve({
      '/garments/g1/size-chart': chart('NEEDS_REVIEW', { warnings: ['S1:RANGE:M/CHEST=109.0'] }),
      '/size-charts/c1/confirm': chart('CONFIRMED', { userEdited: true }),
    })
    show()
    expect(await screen.findByText('숫자가 이상해요 (M/가슴=109.0)')).toBeTruthy()
    fireEvent.change(screen.getByLabelText('M CHEST'), { target: { value: '54.' } })
    expect((screen.getByLabelText('M CHEST') as HTMLInputElement).value).toBe('54.')
    fireEvent.change(screen.getByLabelText('M CHEST'), { target: { value: '54.5' } })
    fireEvent.change(screen.getByLabelText('S LENGTH'), { target: { value: '' } })
    fireEvent.click(screen.getByText('M로 저장'))
    await waitFor(() => expect(calls.some((c) => c.url.endsWith('/size-charts/c1/confirm'))).toBe(true))
    const body = JSON.parse(calls.find((c) => c.url.endsWith('/confirm'))!.body!)
    expect(body).toEqual({
      ownedSize: 'M',
      rows: [{ label: 'S', cm: { CHEST: 52 } }, { label: 'M', cm: { LENGTH: 70, CHEST: 54.5 } }],
    })
    expect(await screen.findByText('M 사이즈로 저장됨 (직접 고침)')).toBeTruthy()
  })

  it('asks for the bought size of a clean reading', async () => {
    const calls = serve({
      '/garments/g1/size-chart': chart('READY', { ownedSize: undefined }),
      '/size-charts/c1/size': chart('CONFIRMED', { ownedSize: 'S' }),
    })
    show()
    fireEvent.click(await screen.findByRole('button', { name: 'S' }))
    await waitFor(() => expect(calls.some((c) => c.body === JSON.stringify({ label: 'S' }))).toBe(true))
    expect(await screen.findByText('S 사이즈로 저장됨')).toBeTruthy()
  })
})
