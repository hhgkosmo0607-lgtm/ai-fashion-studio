import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { LockGate } from './LockGate'

function serve(status: { locked: boolean; loggedIn: boolean }, loginStatus = 200) {
  let current = status
  vi.stubGlobal('fetch', vi.fn(async (url: string) => {
    if (url.endsWith('/auth/login')) {
      if (loginStatus !== 200) return new Response(JSON.stringify(current), { status: loginStatus })
      current = { locked: true, loggedIn: true }
    }
    return new Response(JSON.stringify(current), { status: 200 })
  }))
}

function show() {
  render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <LockGate><p>안쪽 화면</p></LockGate>
  </QueryClientProvider>)
}

function enter(password: string) {
  fireEvent.change(screen.getByLabelText('비밀번호'), { target: { value: password } })
  fireEvent.click(screen.getByRole('button', { name: '열기' }))
}

afterEach(() => { cleanup(); vi.unstubAllGlobals() })

describe('LockGate', () => {
  it('shows the app right away when there is no password', async () => {
    serve({ locked: false, loggedIn: false })
    show()
    expect(await screen.findByText('안쪽 화면')).toBeTruthy()
  })

  it('opens with the right password', async () => {
    serve({ locked: true, loggedIn: false })
    show()
    await screen.findByLabelText('비밀번호')
    expect(screen.queryByText('안쪽 화면')).toBeNull()
    enter('pw')
    expect(await screen.findByText('안쪽 화면')).toBeTruthy()
  })

  it('says the password is wrong', async () => {
    serve({ locked: true, loggedIn: false }, 401)
    show()
    await screen.findByLabelText('비밀번호')
    enter('nope')
    expect(await screen.findByText('비밀번호가 맞지 않아요.')).toBeTruthy()
  })

  it('says to wait when logins are paused after too many wrong passwords', async () => {
    serve({ locked: true, loggedIn: false }, 429)
    show()
    await screen.findByLabelText('비밀번호')
    enter('pw')
    expect(await screen.findByText(/5분 뒤에 다시/)).toBeTruthy()
  })
})
