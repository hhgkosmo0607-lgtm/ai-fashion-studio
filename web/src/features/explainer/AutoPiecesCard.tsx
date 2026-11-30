import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { api, errorText, postJson } from '../../api/client'
import type { components } from '../../api/schema'
import ui from '../../components/ui.module.css'
import styles from './AutoPiecesCard.module.css'

type AutoView = components['schemas']['AutoView']

const LANE_KO: Record<string, string> = { OUTFIT: '코디', HISTORY: '역사', CURIOSITY: '신기한 것' }

/**
 * Pieces made without asking back (docs/TRACKS.md): "/post" in Telegram takes the next topic from this pool, writes,
 * checks, settles by rule and sends the result. Here the user fills the pool and can start one by hand.
 */
export function AutoPiecesCard() {
  const queryClient = useQueryClient()
  const [lane, setLane] = useState('OUTFIT')
  const [topic, setTopic] = useState('')
  const auto = useQuery({
    queryKey: ['auto'],
    queryFn: () => api<AutoView>('/auto'),
    // the suggested topics appear by themselves when the AI is done
    refetchInterval: (query) => (query.state.data?.suggesting ? 4000 : false),
  })
  const done = (value: AutoView) => queryClient.setQueryData(['auto'], value)
  const add = useMutation({
    mutationFn: () => postJson<AutoView>('/auto/topics', { lane, topic: topic.trim() }),
    onSuccess: (value) => { done(value); setTopic('') },
  })
  const remove = useMutation({ mutationFn: (id: string) => postJson<AutoView>(`/auto/topics/${id}`, {}, 'DELETE'), onSuccess: done })
  const suggest = useMutation({ mutationFn: () => postJson<AutoView>('/auto/topics/suggest', {}), onSuccess: done })
  const start = useMutation({
    mutationFn: () => postJson<AutoView>('/auto/start', {}),
    onSuccess: (value) => { done(value); queryClient.invalidateQueries({ queryKey: ['explainers'] }) },
  })
  const data = auto.data
  if (!data) return null
  const waiting = (data.topics ?? []).filter((t) => !t.usedOn)
  return (
    <section className={ui.card} aria-label="알아서 만들기">
      <h2 className={styles.h2}>알아서 만들기 <span className={styles.off}>텔레그램에서 /post</span></h2>
      <p className={styles.hint}>
        텔레그램에서 <b>/post</b>를 보내면 아래 주제에서 하나 골라 (코디 → 역사 → 신기한 것 순서) 원고·검증·사진·승인까지 알아서 하고,
        캐러셀·릴스·중국어판을 보내 드려요. <b>/post 주제</b>처럼 주제를 직접 줄 수도 있어요. 틀림으로 표시된 내용이 있으면 멈추고 물어봐요.
      </p>
      <form className={styles.add} onSubmit={(e) => { e.preventDefault(); add.mutate() }}>
        <select value={lane} onChange={(e) => setLane(e.target.value)} aria-label="갈래">
          {Object.entries(LANE_KO).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </select>
        <input value={topic} onChange={(e) => setTopic(e.target.value)} maxLength={200} placeholder="주제 넣기 (예: 로퍼의 종류와 고르는 법)" aria-label="주제" />
        <button className={ui.secondary} disabled={topic.trim().length < 2 || add.isPending}>넣기</button>
      </form>
      <button className={ui.secondary} disabled={suggest.isPending || data.suggesting}
        onClick={() => confirm('AI에게 갈래마다 주제 3개씩 제안받을까요? ChatGPT 한도를 조금 써요.') && suggest.mutate()}>
        {data.suggesting ? 'AI가 주제를 생각하는 중…' : 'AI에게 주제 제안받기'}
      </button>
      {data.suggestFailure && !data.suggesting && <p className={ui.error}>주제 제안을 받지 못했어요. 잠시 뒤에 다시 해 주세요.</p>}
      {(add.error || start.error || suggest.error) && <p className={ui.error}>{errorText(add.error ?? start.error ?? suggest.error)}</p>}
      <ul className={styles.topics}>
        {waiting.map((t) => (
          <li key={t.id}>
            <span className={styles.lane}>{LANE_KO[t.lane ?? ''] ?? t.lane}</span>
            <span className={styles.topic}>{t.topic}</span>
            <button onClick={() => remove.mutate(t.id!)} disabled={remove.isPending} aria-label={`${t.topic} 빼기`}>빼기</button>
          </li>
        ))}
      </ul>
      {waiting.length === 0 && <p className={styles.hint}>기다리는 주제가 없어요. 주제를 넣어 주세요.</p>}
      <button className={`${ui.secondary} ${ui.wide}`} disabled={start.isPending || waiting.length === 0}
        onClick={() => confirm('주제 풀에서 하나 골라 지금 만들까요? ChatGPT 한도를 써요.') && start.mutate()}>
        {start.isPending ? '시작하는 중…' : '여기서 하나 지금 만들기'}
      </button>
      {(data.pieces?.length ?? 0) > 0 && <ul className={styles.runs}>
        {data.pieces!.slice(0, 7).map((p) => (
          <li key={p.explainerId}>
            <span>{new Date(p.createdAt ?? '').toLocaleDateString('ko-KR')}</span>
            <span>{p.lane ? LANE_KO[p.lane] ?? p.lane : '직접 준 주제'}</span>
            <Link to={`/explainers/${p.explainerId}`}>보기</Link>
          </li>
        ))}
      </ul>}
    </section>
  )
}
