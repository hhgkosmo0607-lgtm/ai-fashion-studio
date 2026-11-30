import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { SaveButton } from './ExportResults'

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('SaveButton', () => {
  it('does not save a refused download as a photo and sends the user back to the lock screen', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response('{"code":"LOCKED"}', { status: 401 })))
    const createObjectURL = vi.fn(() => 'blob:x')
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL }))
    const client = new QueryClient()
    const invalidate = vi.spyOn(client, 'invalidateQueries')
    render(<QueryClientProvider client={client}><SaveButton files={[{ name: '01.jpg', url: '/f/01.jpg' }]} label="저장" /></QueryClientProvider>)
    fireEvent.click(screen.getByText('저장'))
    expect(await screen.findByText(/로그인이 끝났어요/)).toBeTruthy()
    expect(createObjectURL).not.toHaveBeenCalled()
    expect(invalidate).toHaveBeenCalledWith({ queryKey: ['auth'] })
  })
})
