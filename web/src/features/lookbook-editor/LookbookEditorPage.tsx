import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router'
import { api, errorText, postJson, type SlideView } from '../../api/client'
import { Page } from '../../components/Page'
import ui from '../../components/ui.module.css'
import styles from './LookbookEditorPage.module.css'

const FIELD_KO: Record<string, string> = {
  titleEn: '영문 제목',
  subtitleEn: '영문 부제',
  titleKo: '한글 제목',
  kicker: '머리말',
  concept: '설명',
  heading: '제목',
  headingEn: '영문 제목',
  recipeHeading: '레시피 제목',
  rationale: '스타일링 근거',
  headingKo: '한글 제목',
}

const TYPE_KO: Record<string, string> = {
  COVER: '표지', OUTFIT: '코디', OUTFIT_DETAIL: '디테일', COLOR_GUIDE: '컬러 가이드',
  LAYERING_GUIDE: '레이어링 가이드', CLOSING: '마무리',
}

export function LookbookEditorPage() {
  const { id } = useParams()
  const queryClient = useQueryClient()
  const [index, setIndex] = useState(0)
  const slides = useQuery({ queryKey: ['slides', id], queryFn: () => api<SlideView[]>(`/lookbooks/${id}/slides`) })
  const compose = useMutation({
    mutationFn: () => postJson<SlideView[]>(`/lookbooks/${id}/slides`, {}),
    onSuccess: (data) => queryClient.setQueryData(['slides', id], data),
  })

  const list = slides.data ?? []
  const slide = list[index]
  const W = 1080
  const H = 1350

  return (
    <Page title="룩북 편집" step={4}>
      <div className={ui.stack}>
        {slides.data?.length === 0 && (
          <section className={ui.card}>
            <p className={styles.muted}>고른 사진으로 캐러셀 16장을 만들어요. 릴스는 이 장들을 이어 붙여요. 글자는 언제든 고칠 수 있고 비용이 들지 않아요.</p>
            {compose.isError && <p className={ui.error}>{errorText(compose.error)}</p>}
            <button className={`${ui.button} ${ui.wide}`} disabled={compose.isPending} onClick={() => compose.mutate()}>
              룩북 페이지 만들기
            </button>
          </section>
        )}

        {!!list.length && slide && (
          <>
            <div className={styles.workspace}>
            <div className={styles.previewCol}>
              <Preview slideId={slide.id!} revision={slide.contentRevision ?? 0} width={W} height={H} />
            </div>
            <div className={ui.stack}>
            <div className={styles.rail}>
              {list.map((s, i) => (
                <button key={s.id} className={i === index ? styles.dotOn : styles.dot} onClick={() => setIndex(i)} aria-label={`${i + 1}번 ${TYPE_KO[s.type ?? ''] ?? s.type}`} title={TYPE_KO[s.type ?? ''] ?? s.type}>
                  {i + 1}
                </button>
              ))}
            </div>
            <SlideForm key={slide.id} slide={slide} onSaved={() => queryClient.invalidateQueries({ queryKey: ['slides', id] })} />
            <Link to={`/lookbooks/${id}/results`} className={`${ui.button} ${ui.wide} ${styles.next}`}>
              다음: 캐러셀·릴스 만들기
            </Link>
            <button className={`${ui.secondary} ${ui.wide}`} onClick={() => confirm('사진 선택을 반영해 페이지를 다시 만들까요? 고친 글자는 처음으로 돌아가요.') && compose.mutate()}>
              사진 바꾼 뒤 다시 구성
            </button>
            </div>
            </div>
          </>
        )}
      </div>
    </Page>
  )
}

/** The real slide HTML in an iframe, scaled to the phone width: what you see is what gets rendered. */
function Preview({ slideId, revision, width, height }: { slideId: string; revision: number; width: number; height: number }) {
  const [box, setBox] = useState<HTMLDivElement | null>(null)
  const [scale, setScale] = useState(0.3)
  useEffect(() => {
    if (!box) return
    const update = () => setScale(box.clientWidth / width)
    update()
    const ro = new ResizeObserver(update)
    ro.observe(box)
    return () => ro.disconnect()
  }, [box, width])
  return (
    <div ref={setBox} className={styles.preview} style={{ height: height * scale }}>
      <iframe
        title="슬라이드 미리보기"
        src={`/api/v1/slides/${slideId}/preview.html?r=${revision}`}
        style={{ width, height, transform: `scale(${scale})` }}
      />
    </div>
  )
}

function SlideForm({ slide, onSaved }: { slide: SlideView; onSaved: () => void }) {
  const editable = Object.entries(slide.content ?? {}).filter(([k, v]) => typeof v === 'string' && k in FIELD_KO)
  const [text, setText] = useState<Record<string, string>>(Object.fromEntries(editable) as Record<string, string>)
  const [cropY, setCropY] = useState(slide.cropY ?? 50)
  const [cropX, setCropX] = useState(slide.cropX ?? 50)
  const save = useMutation({
    mutationFn: () => postJson(`/slides/${slide.id}`, { text, cropX, cropY }, 'PATCH'),
    onSuccess: onSaved,
  })
  return (
    <section className={ui.card}>
      {editable.map(([k]) => (
        <label key={k} className={ui.field}>
          {FIELD_KO[k]}
          {k === 'concept' ? (
            <textarea rows={3} value={text[k]} onChange={(e) => setText({ ...text, [k]: e.target.value })} />
          ) : (
            <input value={text[k]} onChange={(e) => setText({ ...text, [k]: e.target.value })} />
          )}
        </label>
      ))}
      {slide.assetId && (
        <>
          <label className={ui.field}>
            사진 위치 (위아래) {Math.round(cropY)}%
            <input type="range" min={0} max={100} value={cropY} onChange={(e) => setCropY(Number(e.target.value))} />
          </label>
          <label className={ui.field}>
            사진 위치 (좌우) {Math.round(cropX)}%
            <input type="range" min={0} max={100} value={cropX} onChange={(e) => setCropX(Number(e.target.value))} />
          </label>
        </>
      )}
      {save.isError && <p className={ui.error}>{errorText(save.error)}</p>}
      <button className={`${ui.button} ${ui.wide}`} disabled={save.isPending} onClick={() => save.mutate()}>
        {save.isSuccess ? '저장했어요' : '이 페이지 저장'}
      </button>
    </section>
  )
}
