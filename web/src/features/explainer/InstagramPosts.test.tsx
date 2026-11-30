import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { ExportView } from '../../api/client'
import { InstagramPosts } from './InstagramPosts'
import { failureText } from './instagramFailure'

type Post = { id: string; kind: string; status: string; permalink?: string | null; failure?: string | null }

const ready = [{ id: 'x1', kind: 'CAROUSEL', status: 'READY' }, { id: 'x2', kind: 'REEL', status: 'READY' }] as unknown as ExportView[]

function serve(posts: Post[], available = true, onPost?: () => Response) {
  const calls: { url: string; method: string }[] = []
  vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    calls.push({ url, method })
    if (method === 'POST' && onPost) return onPost()
    return new Response(JSON.stringify({ available, posts }), { status: 200 })
  }))
  return calls
}

function show(exports: ExportView[] = ready) {
  render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <InstagramPosts explainerId="e1" exports={exports} />
  </QueryClientProvider>)
}

afterEach(() => { cleanup(); vi.unstubAllGlobals(); vi.restoreAllMocks() })

describe('InstagramPosts', () => {
  it('says how to set it up and shows no button when publishing is not configured', async () => {
    serve([], false)
    show()
    expect(await screen.findByText(/아직 설정되지 않았어요/)).toBeTruthy()
    expect(screen.queryByRole('button')).toBeNull()
  })

  it('posts only after the person confirms', async () => {
    const calls = serve([])
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false)
    show()
    fireEvent.click(await screen.findByRole('button', { name: '캐러셀 게시' }))
    expect(confirm).toHaveBeenCalled()
    expect(calls.filter((c) => c.method === 'POST')).toHaveLength(0)

    confirm.mockReturnValue(true)
    fireEvent.click(screen.getByRole('button', { name: '캐러셀 게시' }))
    await waitFor(() => expect(calls.filter((c) => c.method === 'POST')).toHaveLength(1))
  })

  it('has no button for a post that is up or on its way, and offers another try after a failure', async () => {
    serve([
      { id: 'p1', kind: 'CAROUSEL', status: 'PUBLISHED', permalink: 'https://www.instagram.com/p/abc/' },
      { id: 'p2', kind: 'REEL', status: 'FAILED', failure: 'INSTAGRAM_190: token expired' },
    ])
    show()
    expect((await screen.findByRole('link', { name: '보기' })).getAttribute('href')).toBe('https://www.instagram.com/p/abc/')
    expect(screen.getByText('인스타그램이 거절했어요: token expired')).toBeTruthy()
    expect(screen.getAllByRole('button').map((b) => b.textContent)).toEqual(['다시 올리기'])
  })

  it('keeps the button off until the files are made', async () => {
    serve([])
    show([])
    const button = await screen.findByRole('button', { name: '캐러셀를 먼저 만들어 주세요' }) as HTMLButtonElement
    expect(button.disabled).toBe(true)
  })

  it('explains in Korean when the last try could not be confirmed, instead of posting again', async () => {
    serve([{ id: 'p1', kind: 'CAROUSEL', status: 'FAILED', failure: 'INSTAGRAM_UNCONFIRMED: could not confirm' }], true,
      () => new Response(JSON.stringify({ code: 'POST_UNCONFIRMED', detail: 'cannot tell yet' }), { status: 409 }))
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    show()
    expect(await screen.findByText(/올라갔는지 확인하지 못했어요/)).toBeTruthy()
    fireEvent.click(await screen.findByRole('button', { name: '확인하고 다시 올리기' }))
    expect(await screen.findByText(/아직 확인하지 못했어요/)).toBeTruthy()
  })
})

describe('failureText', () => {
  it('puts our own codes in Korean and keeps an unknown one as it is', () => {
    expect(failureText('INSTAGRAM_NETWORK: publish: network error')).toContain('연결하지 못했어요')
    expect(failureText('INSTAGRAM_CONTAINER_ERROR: Instagram could not prepare the media (ERROR)')).toContain('받아들이지 않았어요')
    expect(failureText('R2_UPLOAD: refused')).toBe('올리지 못했어요 (R2_UPLOAD: refused)')
  })
})
