import { useQuery } from '@tanstack/react-query'
import { api, type JobView } from './client'

const ACTIVE = new Set(['QUEUED', 'RUNNING'])

/** Polls a background job every 2 s while it is queued or running (ARCHITECTURE: polling, no websockets). */
export function useJob(jobId: string | undefined) {
  return useQuery({
    queryKey: ['job', jobId],
    queryFn: () => api<JobView>(`/jobs/${jobId}`),
    enabled: !!jobId,
    refetchInterval: (q) => (q.state.data && !ACTIVE.has(q.state.data.status ?? '') ? false : 2000),
  })
}

export function jobMessage(job: JobView | undefined): string | undefined {
  switch (job?.status) {
    case 'QUEUED':
      return '순서를 기다리는 중…'
    case 'RUNNING':
      return 'AI가 작업 중… (보통 20초~1분)'
    case 'BLOCKED_QUOTA':
      return `ChatGPT 사용 한도에 걸렸어요. 한도가 풀리면 이어서 할 수 있어요. (${job.lastErrorMessage ?? ''})`
    case 'BLOCKED_BUDGET':
      return '예산 한도를 넘어 멈췄어요.'
    case 'FAILED':
      return `실패했어요: ${job.lastErrorMessage ?? job.lastErrorCode ?? ''}`
    default:
      return undefined
  }
}
