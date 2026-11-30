import { useQuery } from '@tanstack/react-query'
import { api } from '../api/client'
import type { components } from '../api/schema'
import ui from '../components/ui.module.css'
import styles from './QuotaNotice.module.css'

type QuotaWait = components['schemas']['QuotaWait']

const time = new Intl.DateTimeFormat('ko-KR', { hour: '2-digit', minute: '2-digit', hourCycle: 'h23' })

/**
 * Jobs stopped by the ChatGPT plan's limit were shown nowhere: screens kept saying "만드는 중" (review of 2026-11-27).
 * One line above every screen while any job waits. A failed read draws nothing; this notice must never break a page.
 */
export function QuotaNotice() {
  const wait = useQuery({
    queryKey: ['jobs', 'quota-wait'],
    queryFn: () => api<QuotaWait>('/jobs/quota-wait'),
    refetchInterval: 60_000,
    retry: false,
  })
  if (!wait.data?.jobs || wait.data.jobs <= 0) return null
  const at = wait.data.nextCheckAt ? ` · ${time.format(new Date(wait.data.nextCheckAt))}에 다시 시도해요` : ''
  return (
    <p className={`${ui.notice} ${styles.notice}`} role="status">
      ChatGPT 한도에 걸려 기다리는 작업 {wait.data.jobs}개{at}
    </p>
  )
}
