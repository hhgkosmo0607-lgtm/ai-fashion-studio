import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useParams } from 'react-router'
import { api, assetUrl, errorText, postJson, type AssetView, type GenerationView } from '../../api/client'
import { Page } from '../../components/Page'
import ui from '../../components/ui.module.css'
import styles from './GenerationProgressPage.module.css'

const VERDICT_KO: Record<string, string> = { PASS: '통과', WARN: '확인 필요', FAIL: '문제 있음' }

export function GenerationProgressPage() {
  const { id } = useParams()
  const queryClient = useQueryClient()
  const view = useQuery({
    queryKey: ['generation', id],
    queryFn: () => api<GenerationView>(`/lookbooks/${id}/generation`),
    // images take 1–3 minutes each; poll while anything is still on its way
    refetchInterval: (q) => (busy(q.state.data) ? 4000 : false),
  })
  // another take costs an image: one request at a time, and a refusal (the per-look limit) is shown
  const regenerate = useMutation({
    mutationFn: (look: { outfitId: string; note: string }) =>
      postJson<GenerationView>(`/lookbooks/${id}/outfits/${look.outfitId}/regenerate`, { note: look.note }),
    onSettled: () => queryClient.invalidateQueries({ queryKey: ['generation', id] }),
  })
  const refresh = () => queryClient.invalidateQueries({ queryKey: ['generation', id] })
  const action = useMutation({ mutationFn: (path: string) => postJson<GenerationView>(path, {}), onSuccess: refresh })
  const [opened, setOpened] = useState<AssetView>()

  const v = view.data
  const status = v?.lookbookStatus
  const models = v?.models ?? []
  const modelApproved = models.length > 0 && models.every((m) => m.status === 'APPROVED')
  // the server counts the jobs still on their way; with none left, a missing picture is one that could not be made
  const waiting = (v?.activeJobs ?? 0) > 0
  const reviewable = status === 'REVIEW' || status === 'COMPOSED' || status === 'EXPORTED'
  const missing = reviewable && !waiting && ((v?.cover ?? []).length === 0 || (v?.looks ?? []).some((l) => (l.assets ?? []).length === 0))

  // nothing is offered until the page knows what is already there: a button shown too early would pay for images twice
  if (!v) {
    return (
      <Page title="이미지 생성" step={3}>
        {view.isError ? (
          <div className={ui.stack}>
            <p className={ui.error}>{errorText(view.error)}</p>
            <button className={ui.secondary} onClick={() => view.refetch()}>
              다시 불러오기
            </button>
          </div>
        ) : (
          <p className={ui.notice}>불러오는 중…</p>
        )}
      </Page>
    )
  }

  return (
    <Page title="이미지 생성" step={3}>
      <div className={ui.stack}>
        {action.isError && <p className={ui.error}>{errorText(action.error)}</p>}
        {regenerate.isError && <p className={ui.error}>{errorText(regenerate.error)}</p>}

        <section className={ui.card}>
          <h2 className={styles.h2}>1. 모델 고르기</h2>
          {models.length === 0 && (
            <>
              <p className={styles.muted}>이 룩북에서 모든 코디를 입을 모델을 먼저 만들어요. 후보 2명이 나오면 한 명을 골라 주세요. (약 3–5분)</p>
              <button className={`${ui.button} ${ui.wide}`} disabled={action.isPending} onClick={() => action.mutate(`/lookbooks/${id}/model`)}>
                모델 후보 만들기
              </button>
            </>
          )}
          {models.map((m) => (
            <div key={m.id}>
              {m.status !== 'APPROVED' && m.candidates?.length === 0 && waiting && (
                <p className={ui.notice}>모델 후보를 만드는 중… (1장에 1–3분)</p>
              )}
              {m.status !== 'APPROVED' && m.candidates?.length === 0 && !waiting && (
                <>
                  <p className={ui.error}>모델 후보를 만들지 못했어요.</p>
                  <button className={`${ui.button} ${ui.wide}`} disabled={action.isPending} onClick={() => action.mutate(`/lookbooks/${id}/model`)}>
                    다시 만들기
                  </button>
                </>
              )}
              <div className={styles.grid}>
                {m.candidates?.map((c) => (
                  <figure key={c.id} className={c.id === m.selectedAssetId ? styles.chosen : styles.tile}>
                    <img src={assetUrl(c.id)} alt="모델 후보" onClick={() => setOpened(c)} />
                    {m.status !== 'APPROVED' && (
                      <button className={ui.button} onClick={() => action.mutate(`/assets/${c.id}/approve-model`)}>
                        이 모델로
                      </button>
                    )}
                  </figure>
                ))}
              </div>
            </div>
          ))}
        </section>

        <section className={ui.card}>
          <h2 className={styles.h2}>2. 코디 6장 + 커버</h2>
          {modelApproved && status === 'MODEL_READY' && (
            <>
              <p className={styles.muted}>코디 6장과 커버 1장을 만들고, AI가 하나씩 검사해 좋은 것을 골라 둬요. 약 20–35분 걸리고, 휴대폰을 꺼도 계속돼요.</p>
              <button className={`${ui.button} ${ui.wide}`} disabled={action.isPending} onClick={() => action.mutate(`/lookbooks/${id}/looks`)}>
                이미지 만들기 시작
              </button>
            </>
          )}
          {!modelApproved && <p className={styles.muted}>모델을 고르면 시작할 수 있어요.</p>}
          {status === 'GENERATING' && <p className={ui.notice}>만드는 중이에요. 다 되면 여기서 고르면 돼요.</p>}
          {missing && (
            <>
              <p className={ui.error}>만들지 못한 이미지가 있어요.</p>
              <button className={`${ui.button} ${ui.wide}`} disabled={action.isPending} onClick={() => action.mutate(`/lookbooks/${id}/looks`)}>
                빠진 이미지 다시 만들기
              </button>
            </>
          )}

          {v?.cover && v.cover.length > 0 && (
            <Look title="커버" assets={v.cover} waiting={waiting} onOpen={setOpened} onSelect={(a) => action.mutate(`/assets/${a.id}/select`)} />
          )}
          {v?.looks?.map((l) => (
            <Look
              key={l.outfitId}
              title={`${String(l.position).padStart(2, '0')} ${l.titleKo}`}
              assets={l.assets ?? []}
              waiting={waiting}
              regenerating={regenerate.isPending}
              onOpen={setOpened}
              onSelect={(a) => action.mutate(`/assets/${a.id}/select`)}
              onRegenerate={() => {
                const note = prompt('고칠 점이 있으면 적어 주세요 (예: 손을 주머니에). 없으면 비워 두세요.')
                // [취소] gives null: nothing is made. An empty answer is a take without a note.
                if (note !== null && l.outfitId) regenerate.mutate({ outfitId: l.outfitId, note })
              }}
            />
          ))}
          {reviewable && (
            <Link to={`/lookbooks/${id}/editor`} className={`${ui.button} ${ui.wide} ${styles.next}`}>
              다음: 룩북 편집
            </Link>
          )}
        </section>
      </div>

      {opened && (
        <div className={styles.viewer} onClick={() => setOpened(undefined)}>
          <img src={assetUrl(opened.id)} alt="" />
          {opened.quality && (
            <div className={styles.report}>
              <strong>{VERDICT_KO[opened.quality.verdict ?? ''] ?? ''}</strong> {opened.quality.summaryKo}
              <ul>
                {Object.entries(opened.quality.scores ?? {}).map(([k, s]) => (
                  <li key={k} className={s.passed ? undefined : styles.bad}>
                    {k} {s.note}
                  </li>
                ))}
              </ul>
            </div>
          )}
        </div>
      )}
    </Page>
  )
}

function Look(props: {
  title: string
  assets: AssetView[]
  waiting: boolean
  regenerating?: boolean
  onOpen: (a: AssetView) => void
  onSelect: (a: AssetView) => void
  onRegenerate?: () => void
}) {
  return (
    <div className={styles.look}>
      <div className={styles.lookHead}>
        <h3>{props.title}</h3>
        {props.onRegenerate && props.assets.length > 0 && (
          <button className={ui.secondary} disabled={props.regenerating} onClick={props.onRegenerate}>
            다시 만들기
          </button>
        )}
      </div>
      {props.assets.length === 0 && <p className={styles.muted}>{props.waiting ? '대기 중…' : '아직 없어요'}</p>}
      <div className={styles.strip}>
        {props.assets.map((a) => (
          <figure key={a.id} className={a.status === 'SELECTED' ? styles.chosen : styles.tile}>
            <img src={assetUrl(a.id)} alt="" loading="lazy" onClick={() => props.onOpen(a)} />
            <figcaption>
              <span className={styles[`v${a.autoVerdict ?? 'NONE'}`]}>{a.autoVerdict ? VERDICT_KO[a.autoVerdict] : '검사 중'}</span>
              {a.status !== 'SELECTED' && (
                <button onClick={() => props.onSelect(a)}>선택</button>
              )}
            </figcaption>
          </figure>
        ))}
      </div>
    </div>
  )
}

function busy(v: GenerationView | undefined): boolean {
  // no answer yet (still loading, or the request failed): nothing to poll for
  if (!v) return false
  return (v.activeJobs ?? 0) > 0 || v.lookbookStatus === 'GENERATING'
}
