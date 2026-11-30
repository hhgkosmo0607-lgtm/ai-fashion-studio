import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useParams } from 'react-router'
import { api, ApiError, errorText, postJson, type LookbookView, type OutfitView, type StylingView } from '../../api/client'
import { jobMessage, useJob } from '../../api/useJob'
import { ColorChip } from '../../components/ColorChip'
import { Page } from '../../components/Page'
import ui from '../../components/ui.module.css'
import styles from './StylingPage.module.css'

const SLOT_KO: Record<string, string> = {
  OUTER: '아우터',
  TOP: '상의',
  MID_LAYER: '레이어',
  BOTTOM: '하의',
  DRESS: '원피스',
  SHOES: '신발',
  BAG: '가방',
  ACCESSORY: '액세서리',
  SCARF: '스카프',
  EYEWEAR: '안경',
}

const LAYERING_KO: Record<string, string> = {
  OK: '레이어드 넉넉해요',
  TIGHT: '빠듯해요',
  NO: '겹쳐 입기 어려워요',
}

export function StylingPage() {
  const { id } = useParams()
  const queryClient = useQueryClient()
  const lookbook = useQuery({ queryKey: ['lookbook', id], queryFn: () => api<LookbookView>(`/lookbooks/${id}`) })
  const styling = useQuery({
    queryKey: ['styling', id],
    queryFn: () =>
      api<StylingView>(`/lookbooks/${id}/styling`).catch((e) => {
        if (e instanceof ApiError && e.status === 404) return null
        throw e
      }),
    refetchInterval: (q) => (q.state.data?.status === 'SUGGESTING' ? 2000 : false),
  })
  const job = useJob(styling.data?.status === 'SUGGESTING' ? styling.data.jobId : undefined)
  const [mode, setMode] = useState<'AI_FREE' | 'WARDROBE'>('AI_FREE')
  const [notes, setNotes] = useState('')
  const refresh = () => {
    queryClient.invalidateQueries({ queryKey: ['styling', id] })
    queryClient.invalidateQueries({ queryKey: ['lookbook', id] })
  }
  const start = useMutation({
    mutationFn: () => postJson<StylingView>(`/lookbooks/${id}/styling`, { mode, includeWishlist: false, userNotes: notes }),
    onSuccess: refresh,
  })
  const approve = useMutation({
    mutationFn: (positions: number[]) => postJson<StylingView>(`/lookbooks/${id}/outfits/approve`, { positions }),
    onSuccess: refresh,
  })

  const s = styling.data
  // the form is offered only once the page knows there is nothing yet: asking again retires the outfits already there
  const showForm = styling.isSuccess && (!s || s.status === 'FAILED' || job.data?.status === 'FAILED')
  const allApproved = !!s?.outfits?.length && s.outfits.every((o) => o.status === 'APPROVED')

  return (
    <Page title="코디 추천" step={2}>
      <div className={ui.stack}>
        {styling.isPending && <p className={ui.notice}>불러오는 중…</p>}
        {styling.isError && (
          <>
            <p className={ui.error}>{errorText(styling.error)}</p>
            <button className={ui.secondary} onClick={() => styling.refetch()}>
              다시 불러오기
            </button>
          </>
        )}
        {showForm && (
          <section className={ui.card}>
            <div className={ui.row} role="radiogroup" aria-label="코디 방식">
              <button className={mode === 'AI_FREE' ? ui.button : ui.secondary} onClick={() => setMode('AI_FREE')}>
                AI 자유 코디
              </button>
              <button className={mode === 'WARDROBE' ? ui.button : ui.secondary} onClick={() => setMode('WARDROBE')}>
                내 옷장으로
              </button>
            </div>
            <label className={ui.field} style={{ marginTop: 12 }}>
              바라는 점 (선택)
              <input value={notes} placeholder="예: 출근룩 위주, 너무 화려하지 않게" onChange={(e) => setNotes(e.target.value)} />
            </label>
            {start.isError && <p className={ui.error}>{errorText(start.error)}</p>}
            <button className={`${ui.button} ${ui.wide}`} disabled={start.isPending} onClick={() => start.mutate()}>
              코디 6개 추천받기
            </button>
          </section>
        )}

        {s?.status === 'SUGGESTING' && <p className={ui.notice}>{jobMessage(job.data) ?? '코디를 짜는 중…'}</p>}
        {s?.notice && <p className={ui.notice}>{s.notice}</p>}

        {!!s?.outfits?.length && <div className={styles.outfits}>
          {s.outfits.map((o) => (
            <OutfitCard key={o.id} outfit={o} anchorId={lookbook.data?.anchorGarmentId} onApprove={() => approve.mutate([o.position!])} />
          ))}
        </div>}

        {s?.status === 'PROPOSED' && (
          <div className={styles.footer}>
            {allApproved ? (
              <Link to={`/lookbooks/${id}/generation`} className={`${ui.button} ${ui.wide}`} style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', textDecoration: 'none' }}>
                다음: 이미지 생성
              </Link>
            ) : (
              <button className={`${ui.button} ${ui.wide}`} disabled={approve.isPending} onClick={() => approve.mutate([])}>
                전부 승인
              </button>
            )}
            <button className={`${ui.secondary} ${ui.wide}`} disabled={start.isPending} onClick={() => start.mutate()}>
              다시 추천받기
            </button>
          </div>
        )}
      </div>
    </Page>
  )
}

function OutfitCard({ outfit, anchorId, onApprove }: { outfit: OutfitView; anchorId?: string; onApprove: () => void }) {
  return (
    <article className={ui.card}>
      <header className={styles.head}>
        <span className={styles.no}>{String(outfit.position).padStart(2, '0')}</span>
        <div>
          <h2 className={styles.title}>{outfit.titleKo}</h2>
          <p className={styles.en}>{outfit.titleEn}</p>
        </div>
        {outfit.status === 'APPROVED' ? (
          <span className={styles.ok}>승인</span>
        ) : (
          <button className={ui.secondary} onClick={onApprove}>
            승인
          </button>
        )}
      </header>
      <div className={ui.row}>
        {outfit.palette?.map((c) => <ColorChip key={c.hex} hex={c.hex} label={c.nameKo} />)}
      </div>
      <ul className={styles.items}>
        {outfit.items?.map((it, i) => (
          <li key={i}>
            <span className={styles.slot}>{SLOT_KO[it.slot ?? ''] ?? it.slot}</span>
            {it.garmentId ? (it.garmentId === anchorId ? '★ 기준 아이템' : '내 옷장 아이템') : it.descriptionKo}
          </li>
        ))}
      </ul>
      {outfit.layering?.map((layer) => (
        <div className={styles.layering} key={`${layer.innerGarmentId}-${layer.outerGarmentId}`}>
          <strong>{LAYERING_KO[layer.verdict ?? ''] ?? layer.verdict}</strong>
          {layer.reasons?.map((reason, i) => <p key={`reason-${i}`}>{reason}</p>)}
          {layer.notes?.map((note, i) => <p key={`note-${i}`}>{note}</p>)}
        </div>
      ))}
      <p className={styles.concept}>{outfit.concept}</p>
      {outfit.assetsStale && <p className={styles.stale}>바뀐 코디라 이미지를 다시 만들어야 해요.</p>}
    </article>
  )
}
