import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState, type ReactNode } from 'react'
import { api, ApiError, postJson } from '../api/client'
import ui from '../components/ui.module.css'
import styles from './LockGate.module.css'

type Status = { locked: boolean; loggedIn: boolean }

/** Asks for the app password once per device (30-day cookie) when the server has one set. */
export function LockGate({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient()
  const status = useQuery({ queryKey: ['auth'], queryFn: () => api<Status>('/auth/status'), staleTime: 60_000 })
  const [password, setPassword] = useState('')
  const login = useMutation({
    mutationFn: () => postJson<Status>('/auth/login', { password }),
    onSuccess: () => queryClient.invalidateQueries(),
  })
  if (status.isPending) return null
  if (!status.data?.locked || status.data.loggedIn) return <>{children}</>
  return (
    <form
      className={styles.lock}
      onSubmit={(e) => {
        e.preventDefault()
        login.mutate()
      }}
    >
      <h1>AI Fashion Studio</h1>
      <label className={ui.field}>
        비밀번호
        <input type="password" autoComplete="current-password" value={password} onChange={(e) => setPassword(e.target.value)} />
      </label>
      {login.isError && <p className={ui.error}>{login.error instanceof ApiError && login.error.status === 429 ? '여러 번 틀려서 잠시 멈췄어요. 5분 뒤에 다시 해 주세요.' : '비밀번호가 맞지 않아요.'}</p>}
      <button className={`${ui.button} ${ui.wide}`} disabled={!password || login.isPending}>
        열기
      </button>
    </form>
  )
}
