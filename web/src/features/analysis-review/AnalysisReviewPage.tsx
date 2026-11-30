import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router'
import {
  api,
  errorText,
  imageUrl,
  postJson,
  type AnalysisView,
  type GarmentAttributes,
  type GarmentView,
  type LookbookView,
} from '../../api/client'
import { jobMessage, useJob } from '../../api/useJob'
import { ColorChip } from '../../components/ColorChip'
import { Page } from '../../components/Page'
import ui from '../../components/ui.module.css'
import styles from './AnalysisReviewPage.module.css'

const CATEGORIES: Record<string, string> = {
  OUTER: '아우터',
  TOP: '상의',
  BOTTOM: '하의',
  DRESS: '원피스',
  SHOES: '신발',
  BAG: '가방',
  ACCESSORY: '액세서리',
}

export function AnalysisReviewPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const lookbook = useQuery({ queryKey: ['lookbook', id], queryFn: () => api<LookbookView>(`/lookbooks/${id}`) })
  const garmentId = lookbook.data?.anchorGarmentId
  const garment = useQuery({
    queryKey: ['garment', garmentId],
    queryFn: () => api<GarmentView>(`/garments/${garmentId}`),
    enabled: !!garmentId,
  })
  const analysis = useQuery({
    queryKey: ['analysis', garmentId],
    queryFn: () => api<AnalysisView>(`/garments/${garmentId}/analysis`),
    enabled: !!garmentId,
    refetchInterval: (q) => (q.state.data?.status === 'PENDING' ? 2000 : false),
  })
  const job = useJob(analysis.data?.status === 'PENDING' ? analysis.data.jobId : undefined)
  const [form, setForm] = useState<GarmentAttributes>()
  useEffect(() => {
    if (analysis.data?.attributes) setForm(analysis.data.attributes)
  }, [analysis.data?.id, analysis.data?.status]) // eslint-disable-line react-hooks/exhaustive-deps

  const confirm = useMutation({
    mutationFn: () => postJson<AnalysisView>(`/analyses/${analysis.data!.id}/confirm`, { attributes: form }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['analysis', garmentId] })
      navigate(`/lookbooks/${id}/styling`)
    },
  })
  const retry = useMutation({
    mutationFn: () => postJson<AnalysisView>(`/garments/${garmentId}/analysis`, { imageId: garment.data?.primaryImageId }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['analysis', garmentId] }),
  })

  const a = analysis.data
  const set = (patch: Partial<GarmentAttributes>) => setForm((f) => ({ ...f!, ...patch }))
  const text = (key: 'subtype' | 'material' | 'pattern' | 'fit' | 'length', label: string) => (
    <label className={ui.field}>
      {label}
      <input value={form?.[key] ?? ''} onChange={(e) => set({ [key]: e.target.value })} />
    </label>
  )

  return (
    <Page title="의류 분석 확인" step={1}>
      <div className={styles.layout}>
        <div className={styles.photoCol}>
          {garment.data && <img className={styles.photo} src={imageUrl(garment.data.primaryImageId)} alt={garment.data.displayName} />}
        </div>
        <div className={ui.stack}>

        {a?.status === 'PENDING' && <p className={ui.notice}>{jobMessage(job.data) ?? 'AI가 옷을 살펴보는 중…'}</p>}
        {a?.status === 'FAILED' && (
          <div className={ui.error}>
            분석에 실패했어요. <button className={ui.secondary} onClick={() => retry.mutate()}>다시 분석</button>
          </div>
        )}
        {job.data?.status === 'FAILED' && (
          <button className={ui.secondary} onClick={() => retry.mutate()}>
            다시 분석
          </button>
        )}

        {form && a && a.status !== 'PENDING' && (
          <>
            {a.status === 'CONFIRMED' && <p className={ui.notice}>확정된 분석입니다. 고쳐서 다시 확정할 수 있어요.</p>}
            <label className={ui.field}>
              종류
              <select value={form.category} onChange={(e) => set({ category: e.target.value as GarmentAttributes['category'] })}>
                {Object.entries(CATEGORIES).map(([k, v]) => (
                  <option key={k} value={k}>
                    {v}
                  </option>
                ))}
              </select>
            </label>
            {text('subtype', '세부 종류')}
            <div className={ui.field}>
              색
              <div className={ui.row}>
                {form.colors?.map((c, i) => (
                  <ColorChip key={i} hex={c.hex} label={`${c.nameKo} ${c.hex}`} />
                ))}
                {a.measuredHex && <ColorChip hex={a.measuredHex} label={`사진에서 측정 ${a.measuredHex}`} />}
              </div>
              {a.colorMismatch && <span className={styles.warn}>AI 색과 측정 색이 꽤 달라요. 실제 옷에 가까운 쪽을 확인해 주세요.</span>}
            </div>
            {text('material', '소재')}
            {text('pattern', '패턴')}
            {text('fit', '핏')}
            {text('length', '기장')}
            <label className={ui.field}>
              디테일 (한 줄에 하나)
              <textarea
                rows={6}
                value={form.details?.join('\n') ?? ''}
                onChange={(e) => set({ details: e.target.value.split('\n') })}
              />
            </label>
            {a.visibleText && <p className={styles.muted}>사진 속 글자: {a.visibleText} (결과물에는 넣지 않아요)</p>}
            {confirm.isError && <p className={ui.error}>{errorText(confirm.error)}</p>}
            <button className={`${ui.button} ${ui.wide}`} disabled={confirm.isPending} onClick={() => confirm.mutate()}>
              확정하고 코디 만들기
            </button>
          </>
        )}
        </div>
      </div>
    </Page>
  )
}
