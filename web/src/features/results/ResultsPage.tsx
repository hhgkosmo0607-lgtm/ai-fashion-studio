import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useParams } from 'react-router'
import { api, errorText, postJson, type ExportView } from '../../api/client'
import { Page } from '../../components/Page'
import { ExportResults } from '../../components/ExportResults'
import ui from '../../components/ui.module.css'
import styles from './ResultsPage.module.css'

export function ResultsPage() {
  const { id } = useParams()
  const queryClient = useQueryClient()
  const exports = useQuery({
    queryKey: ['exports', id],
    queryFn: () => api<ExportView[]>(`/lookbooks/${id}/exports`),
    refetchInterval: (q) => (q.state.data?.some((e) => e.status === 'QUEUED' || e.status === 'RENDERING') ? 3000 : false),
  })
  const start = useMutation({
    mutationFn: (kind: 'CAROUSEL' | 'REEL') => postJson<ExportView>(`/lookbooks/${id}/exports`, { kind }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['exports', id] }),
  })
  return (
    <Page title="결과물" step={5}>
      <div className={ui.stack}>
        {start.isError && <p className={ui.error}>{errorText(start.error)}</p>}
        <ExportResults exports={exports.data} onStart={(kind) => start.mutate(kind)} busy={start.isPending} />
        <p className={styles.note}>인스타그램에 올릴 때 "AI 정보" 라벨을 붙여 주세요. 사진 속 옷은 실제 판매 상품이 아니에요.</p>
      </div>
    </Page>
  )
}
