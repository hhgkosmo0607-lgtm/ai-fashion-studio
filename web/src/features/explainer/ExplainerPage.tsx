import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useParams } from 'react-router'
import { ApiError, api, errorText, postJson, type ExportView } from '../../api/client'
import { Page } from '../../components/Page'
import { ExportResults } from '../../components/ExportResults'
import ui from '../../components/ui.module.css'
import { ChineseEdition } from './ChineseEdition'
import { InstagramPosts } from './InstagramPosts'
import { GENRE_KO, KIND_KO, STATUS_KO, type ExplainerView, type ManuscriptView, type Slide, type TranslationView } from './types'
import styles from './ExplainerPage.module.css'

type Item = { id: string; text: string; label?: string; set: (value: string) => ManuscriptView; deletable?: boolean }

/**
 * One page per explainer. A bar on top always says what is left and offers the next step; flagged items carry their
 * actions (apply the suggestion, keep, delete); any text is edited by clicking it. "Only what needs me" hides the rest.
 */
export function ExplainerPage() {
  const { id } = useParams()
  const queryClient = useQueryClient()
  const key = ['explainer', id]
  const [editing, setEditing] = useState<string | null>(null)
  const [draft, setDraft] = useState('')
  const [exportNotice, setExportNotice] = useState('')
  const [photoError, setPhotoError] = useState('')
  const [onlyTodo, setOnlyTodo] = useState(true)
  const [copied, setCopied] = useState(false)
  const detail = useQuery({
    queryKey: key,
    queryFn: () => api<ExplainerView>(`/explainers/${id}`),
    refetchInterval: (q) => ['WRITING', 'VERIFYING'].includes(q.state.data?.status ?? '') ||
      q.state.data?.images?.some((image) => image.status === 'GENERATING') ? 3000 : false,
  })
  const data = detail.data
  const done = (value: ExplainerView) => queryClient.setQueryData(key, value)
  const action = useMutation({ mutationFn: (path: string) => postJson<ExplainerView>(`/explainers/${id}/${path}`, {}), onSuccess: done })
  const decide = useMutation({
    mutationFn: ({ itemId, choice }: { itemId: string; choice: string }) => postJson<ExplainerView>(`/explainers/${id}/decisions`, { itemId, choice }),
    onSuccess: done,
  })
  const save = useMutation({
    mutationFn: async ({ itemId, manuscript, resolve }: { itemId: string; manuscript: ManuscriptView; resolve: boolean }) => {
      const changed = await postJson<ExplainerView>(`/explainers/${id}/manuscript`, manuscript, 'PUT')
      done(changed)
      return resolve ? postJson<ExplainerView>(`/explainers/${id}/decisions`, { itemId, choice: 'EDIT' }) : changed
    },
    onSuccess: (value) => { done(value); setEditing(null) },
  })
  const approve = useMutation({
    mutationFn: async () => {
      try {
        return await postJson<ExplainerView>(`/explainers/${id}/approve`, { confirmWrong: false })
      } catch (error) {
        if (error instanceof ApiError && error.code === 'EXPLAINER_CONFIRM_WRONG' && confirm('틀림으로 표시된 내용을 그대로 두고 완성할까요?')) {
          return postJson<ExplainerView>(`/explainers/${id}/approve`, { confirmWrong: true })
        }
        throw error
      }
    },
    onSuccess: done,
  })
  const exports = useQuery({
    queryKey: ['explainer-exports', id],
    queryFn: () => api<ExportView[]>(`/explainers/${id}/exports`),
    enabled: data?.status === 'APPROVED',
    refetchInterval: (q) => (q.state.data?.some((e) => e.status === 'QUEUED' || e.status === 'RENDERING') ? 3000 : false),
  })
  // the Chinese (Xiaohongshu) edition is translated automatically after approval
  const translation = useQuery({
    queryKey: ['explainer-translation', id],
    queryFn: () => api<TranslationView>(`/explainers/${id}/translation`),
    enabled: data?.status === 'APPROVED',
    refetchInterval: (q) => (q.state.data?.status === 'PENDING' ? 4000 : false),
  })
  const retranslate = useMutation({
    mutationFn: () => postJson<TranslationView>(`/explainers/${id}/translation`, {}),
    onSuccess: (value) => queryClient.setQueryData(['explainer-translation', id], value),
  })
  const exportChinese = useMutation({
    mutationFn: () => postJson(`/explainers/${id}/exports`, { kind: 'CAROUSEL_ZH' }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['explainer-exports', id] }),
    onError: (error) => setExportNotice(errorText(error)),
  })
  // slides are frozen from the approved manuscript first, then rendered (no AI call)
  const exportFile = useMutation({
    mutationFn: async (kind: 'CAROUSEL' | 'REEL') => {
      await postJson(`/explainers/${id}/slides`, {})
      return postJson(`/explainers/${id}/exports`, { kind })
    },
    onSuccess: () => { setExportNotice(''); queryClient.invalidateQueries({ queryKey: ['explainer-exports', id] }) },
    onError: (error) => setExportNotice(errorText(error)),
  })
  const photoAction = useMutation({
    mutationFn: ({ path, method }: { path: string; method?: string }) =>
      postJson<ExplainerView>(`/explainers/${id}/${path}`, {}, method),
    onSuccess: (value) => { done(value); setPhotoError('') },
    onError: (cause) => setPhotoError(errorText(cause)),
  })
  const error = detail.error ?? action.error ?? decide.error ?? save.error ?? approve.error
  const busy = save.isPending || decide.isPending

  const photoPending = (slide: Slide) => !!slide.photo &&
    !data?.images?.some((image) => image.slideId === slide.id && image.status === 'ACCEPTED')
  const photosLeft = data?.manuscript?.slides?.filter(photoPending).length ?? 0
  const todo = (data?.pending?.length ?? 0) + photosLeft

  function removePhoto(slideId: string) {
    if (confirm('이 사진을 뺄까요? (사진만 있는 장은 장째로 빠져요)')) photoAction.mutate({ path: `slides/${slideId}`, method: 'DELETE' })
  }

  /** Every photo of the piece side by side: look at them together, use them all at once, or fix single ones. */
  function renderGallery(manuscript: ManuscriptView) {
    const photoSlides = (manuscript.slides ?? []).filter((slide) => slide.photo)
    if (photoSlides.length === 0) return null
    const ready = (data?.images ?? []).filter((image) => image.status === 'READY')
    const acceptAll = async () => { for (const image of ready) await photoAction.mutateAsync({ path: `images/${image.imageId}/accept` }) }
    return <section className={`${styles.slide} ${styles.gallery}`} aria-label="사진 모아 보기">
      <h3>사진 {photoSlides.length}장
        {ready.length > 0 && data?.status === 'REVIEW' && <button className={ui.button} disabled={photoAction.isPending} onClick={acceptAll}>{ready.length}장 모두 쓰기</button>}
      </h3>
      <div className={styles.thumbs}>
        {photoSlides.map((slide) => {
          const image = data?.images?.find((entry) => entry.slideId === slide.id)
          const remaining = Math.max(0, 3 - (image?.attempt ?? 0))
          return <figure key={slide.id} className={image?.status === 'ACCEPTED' ? styles.accepted : undefined}>
            {image?.imageId && image.status !== 'GENERATING'
              ? <img src={`/api/v1/explainers/${id}/images/${image.imageId}`} alt={`${slide.position}번 장 사진`} loading="lazy" />
              : <div className={styles.thumbWait}>{image?.status === 'FAILED' ? '실패' : '만드는 중'}</div>}
            <figcaption>
              <span>{String(slide.position).padStart(2, '0')} {slide.title}</span>
              {data?.status === 'REVIEW' && <span className={styles.thumbActions}>
                {image?.status === 'READY' && <button disabled={photoAction.isPending} onClick={() => photoAction.mutate({ path: `images/${image.imageId}/accept` })}>쓰기</button>}
                {image?.status === 'ACCEPTED' && <em>✓ 사용</em>}
                {['READY', 'ACCEPTED', 'FAILED'].includes(image?.status ?? '') && remaining > 0 &&
                  <button disabled={photoAction.isPending} onClick={() => photoAction.mutate({ path: `slides/${slide.id}/photo` })}>다시 ({remaining})</button>}
                {image?.status === 'READY' && <button disabled={photoAction.isPending} onClick={() => removePhoto(slide.id!)}>빼기</button>}
              </span>}
            </figcaption>
          </figure>
        })}
      </div>
    </section>
  }

  function renderPhoto(slide: Slide) {
    const image = data?.images?.find((entry) => entry.slideId === slide.id)
    const remaining = Math.max(0, 3 - (image?.attempt ?? 0))
    return <div className={styles.photoReview}>
      {image?.imageId && image.status !== 'GENERATING' && <img className={styles.photoPreview}
        src={`/api/v1/explainers/${id}/images/${image.imageId}`} alt={`${slide.title ?? '원단'} 사진 미리보기`} />}
      {image?.status === 'GENERATING' && <p className={ui.notice}>사진을 만드는 중 (1–2분)</p>}
      {image?.status === 'ACCEPTED' && <p className={styles.ok}>✓ 이 사진을 써요</p>}
      {image?.status === 'FAILED' && <p className={ui.error}>사진 생성 실패: {image.failure || '다시 만들어 주세요.'}</p>}
      {image?.quality === 'FAIL' && <p className={ui.error}>자동 검사: {image.qualityNote || '눈에 띄는 문제가 있어요.'}</p>}
      <div className={styles.actions}>
        {image?.status === 'READY' && <button className={ui.button} disabled={photoAction.isPending}
          onClick={() => photoAction.mutate({ path: `images/${image.imageId}/accept` })}>쓰기</button>}
        {['READY', 'ACCEPTED', 'FAILED'].includes(image?.status ?? '') && remaining > 0 &&
          <button className={ui.secondary} disabled={photoAction.isPending}
            onClick={() => photoAction.mutate({ path: `slides/${slide.id}/photo` })}>다시 만들기 (남은 {remaining}번)</button>}
        {image?.status === 'READY' && <button className={ui.secondary} disabled={photoAction.isPending}
          onClick={() => removePhoto(slide.id!)}>빼기</button>}
      </div>
    </div>
  }

  function start(item: Item) { setEditing(item.id); setDraft(item.text) }
  function keep(itemId: string, verdict?: string) {
    if (verdict === 'WRONG' && !confirm('틀릴 가능성이 있는 내용을 그대로 둘까요?')) return
    decide.mutate({ itemId, choice: 'KEEP_CONFIRMED' })
  }

  function renderItem(item: Item) {
    const finding = data?.findings?.[item.id]
    const pending = !!data?.pending?.includes(item.id)
    const flagged = finding && finding.verdict !== 'OK'
    if (editing === item.id) {
      return <div key={item.id} className={styles.item}>
        <div className={styles.editor}>
          <textarea aria-label={`${item.id} 고치기`} value={draft} autoFocus onChange={(e) => setDraft(e.target.value)} rows={3} />
          <div className={ui.row}>
            <button className={ui.button} disabled={busy || !draft.trim()} onClick={() => save.mutate({ itemId: item.id, manuscript: item.set(draft), resolve: pending })}>저장</button>
            <button className={ui.secondary} onClick={() => setEditing(null)}>취소</button>
          </div>
        </div>
      </div>
    }
    return <div key={item.id} className={`${styles.item} ${pending ? styles.pending : ''} ${finding?.verdict === 'WRONG' ? styles.wrong : ''}`}>
      <button className={styles.text} disabled={busy} onClick={() => start(item)} aria-label={`${item.id} 고치기`}>
        {item.label && <span className={styles.label}>{item.label}</span>}
        {item.text}
        <span className={styles.pencil} aria-hidden="true">✎</span>
      </button>
      {flagged && <div className={styles.finding}>
        <strong>{finding!.verdict === 'WRONG' ? '틀림' : '확인 필요'}</strong> {finding!.reason}
        {finding!.suggestedCorrection && <p className={styles.suggestion}>제안: {finding!.suggestedCorrection}</p>}
      </div>}
      {pending && <div className={styles.actions}>
        {finding?.suggestedCorrection && <button className={ui.button} disabled={busy}
          onClick={() => save.mutate({ itemId: item.id, manuscript: item.set(finding.suggestedCorrection!), resolve: true })}>제안 적용</button>}
        <button className={ui.secondary} disabled={busy} onClick={() => keep(item.id, finding?.verdict)}>그대로 두기</button>
        {item.deletable && <button className={ui.secondary} disabled={busy} onClick={() => decide.mutate({ itemId: item.id, choice: 'DELETE' })}>삭제</button>}
      </div>}
    </div>
  }

  function slideItems(slide: Slide, manuscript: ManuscriptView): Item[] {
    const update = (change: (s: Slide) => Slide) => ({ ...manuscript, slides: (manuscript.slides ?? []).map((s) => s.id === slide.id ? change(s) : s) })
    const prefix = `s${String(slide.position).padStart(2, '0')}`
    const items: Item[] = [{ id: `${prefix}-t`, label: '제목', text: slide.title ?? '', set: (value) => update((s) => ({ ...s, title: value })) }]
    slide.sentences?.forEach((sentence) => items.push({
      id: sentence.id ?? '', text: sentence.text ?? '', deletable: true,
      set: (value) => update((s) => ({ ...s, sentences: (s.sentences ?? []).map((t) => t.id === sentence.id ? { ...t, text: value } : t) })),
    }))
    slide.diagram?.rows?.forEach((row, ri) => row.cells?.forEach((cell, ci) => items.push({
      id: `${prefix}-r${ri + 1}c${ci + 1}`, label: `${slide.diagram?.columns?.[ci] ?? `열 ${ci + 1}`} · ${row.label}`, text: cell,
      set: (value) => update((s) => ({ ...s, diagram: s.diagram && {
        ...s.diagram, rows: (s.diagram.rows ?? []).map((r, i) => i === ri ? { ...r, cells: (r.cells ?? []).map((c, j) => j === ci ? value : c) } : r),
      } })),
    })))
    slide.diagram?.steps?.forEach((step, i) => items.push({
      id: `${prefix}-st${i + 1}`, label: step.label, text: step.detail ?? '',
      set: (value) => update((s) => ({ ...s, diagram: s.diagram && {
        ...s.diagram, steps: (s.diagram.steps ?? []).map((st, j) => j === i ? { ...st, detail: value } : st),
      } })),
    }))
    if (slide.diagram?.kind === 'WEAVE') items.push({
      id: `${prefix}-d`, label: '직조 도식', text: slide.diagram.weavePreset ?? '',
      set: (value) => update((s) => ({ ...s, diagram: s.diagram && { ...s.diagram, weavePreset: value } })),
    })
    return items
  }

  /** The post caption: an item like any other (id "cap"), shown in its own card with a copy button. */
  function renderCaption(manuscript: ManuscriptView) {
    const item: Item = { id: 'cap', text: manuscript.caption ?? '', set: (value) => ({ ...manuscript, caption: value }) }
    const finding = data?.findings?.[item.id]
    const pending = !!data?.pending?.includes(item.id)
    return <section className={`${styles.slide} ${styles.caption}`} aria-label="게시글 캡션">
      <h3>게시글 캡션
        <button className={ui.secondary} onClick={() => { navigator.clipboard?.writeText(item.text); setCopied(true) }}>{copied ? '복사됨' : '복사'}</button>
      </h3>
      {editing === item.id
        ? <div className={styles.editor}>
            <textarea aria-label="캡션 고치기" value={draft} autoFocus onChange={(e) => setDraft(e.target.value)} rows={9} />
            <div className={ui.row}>
              <button className={ui.button} disabled={busy || !draft.trim()} onClick={() => save.mutate({ itemId: item.id, manuscript: item.set(draft), resolve: pending })}>저장</button>
              <button className={ui.secondary} onClick={() => setEditing(null)}>취소</button>
            </div>
          </div>
        : <button className={`${styles.text} ${styles.captionText}`} disabled={busy} onClick={() => start(item)} aria-label="캡션 고치기">{item.text}<span className={styles.pencil} aria-hidden="true">✎</span></button>}
      {finding && finding.verdict !== 'OK' && <div className={styles.finding}><strong>{finding.verdict === 'WRONG' ? '틀림' : '확인 필요'}</strong> {finding.reason}</div>}
      {pending && editing !== item.id && <div className={styles.actions}>
        <button className={ui.secondary} disabled={busy} onClick={() => keep(item.id, finding?.verdict)}>그대로 두기</button>
      </div>}
    </section>
  }

  const reviewing = ['REVIEW', 'APPROVED'].includes(data?.status ?? '')
  const slides = (data?.manuscript?.slides ?? []).filter((slide) => !onlyTodo || todo === 0 || photoPending(slide) ||
    slideItems(slide, data!.manuscript!).some((item) => data?.pending?.includes(item.id)))

  return <Page title="코디·옷 정보">
    <div className={ui.stack}>
      <Link to="/explainers" className={styles.back}>← 옷 정보 목록</Link>
      {detail.isPending && <p className={ui.notice}>불러오는 중…</p>}
      {error && <p className={ui.error}>{errorText(error)}</p>}
      {data && <>
        <section className={styles.bar}>
          <div className={styles.barText}>
            <h2>{data.manuscript?.titleKo || data.topic}</h2>
            <p>
              <span className={styles.chip}>{STATUS_KO[data.status ?? ''] ?? data.status}</span>
              {data.status === 'REVIEW' && (todo > 0 ? `확인할 것 ${todo}개${photosLeft ? ` (사진 ${photosLeft})` : ''}` : '확인할 것이 없어요')}
              {data.status === 'APPROVED' && '완성 — 아래에서 캐러셀을 만들고 볼 수 있어요'}
              {data.status === 'WRITING' && '원고를 쓰는 중 (1–2분)'}
              {data.status === 'VERIFYING' && '다른 AI가 사실을 확인하는 중'}
            </p>
          </div>
          {data.status === 'REVIEW' && <button className={ui.button} disabled={todo > 0 || approve.isPending}
            onClick={() => approve.mutate()}>이대로 완성</button>}
          {data.status === 'FAILED' && <button className={ui.button} disabled={action.isPending} onClick={() => action.mutate('write')}>다시 쓰기</button>}
        </section>
        {data.status === 'FAILED' && <p className={ui.error}>작업에 실패했어요. {data.failure}</p>}
        {data.stale && reviewing && <div className={ui.notice}>
          검증 이후 고친 곳이 있어요. 다시 검증하면 한도 약 2–3%를 써요.{' '}
          <button className={ui.secondary} disabled={action.isPending} onClick={() => action.mutate('verify')}>다시 검증</button>
        </div>}
        {photosLeft > 0 && data.status === 'REVIEW' && <p className={styles.hint}>사진을 먼저 골라 주세요</p>}
        {data.status === 'APPROVED' && <>
          <ExportResults exports={exports.data} onStart={(kind) => exportFile.mutate(kind)} busy={exportFile.isPending} />
          <ChineseEdition translation={translation.data} carousel={exports.data?.find((e) => e.kind === 'CAROUSEL_ZH')}
            busy={retranslate.isPending || exportChinese.isPending} onTranslate={() => retranslate.mutate()} onRender={() => exportChinese.mutate()} />
          <InstagramPosts explainerId={data.id!} exports={exports.data} />
          {exportNotice && <p className={ui.error} role="status">{exportNotice}</p>}
        </>}
        {reviewing && data.manuscript && <>
          {renderGallery(data.manuscript)}
          <div className={styles.filter}>
            <label>디자인
              <select value={data.manuscript.genre ?? 'HERITAGE'} disabled={busy || data.status !== 'REVIEW'}
                onChange={(e) => save.mutate({ itemId: '', manuscript: { ...data.manuscript!, genre: e.target.value }, resolve: false })}>
                {Object.entries(GENRE_KO).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
              </select>
            </label>
            <span>원고 {data.manuscript.slides?.length ?? 0}장 · 글을 누르면 바로 고칠 수 있어요 (AI 호출 없음)</span>
            {todo > 0 && <label><input type="checkbox" checked={onlyTodo} onChange={(e) => setOnlyTodo(e.target.checked)} /> 확인할 것만 보기</label>}
          </div>
          {data.manuscript.caption && (!onlyTodo || todo === 0 || data.pending?.includes('cap')) && renderCaption(data.manuscript)}
          <div className={styles.slides}>
            {slides.map((slide) => <section key={slide.id} className={styles.slide}>
              <h3><span className={styles.pos}>{String(slide.position).padStart(2, '0')}</span>{KIND_KO[slide.kind ?? ''] ?? slide.kind}</h3>
              {slideItems(slide, data.manuscript!).map(renderItem)}
              {slide.photo && renderPhoto(slide)}
            </section>)}
          </div>
        </>}
        {photoError && <p className={ui.error}>{photoError}</p>}
      </>}
    </div>
  </Page>
}
