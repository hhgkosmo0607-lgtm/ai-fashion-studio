import { useMutation, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { api, errorText, postJson, type GarmentView } from '../../api/client'
import { Page } from '../../components/Page'
import ui from '../../components/ui.module.css'
import { AutoPiecesCard } from './AutoPiecesCard'
import { STATUS_KO, type ExplainerView } from './types'
import styles from './ExplainerListPage.module.css'

// both kinds this area makes: outfit pieces (several looks on one theme, no garment needed) and knowledge pieces
const EXAMPLES = ['아메카지 코디', '미니멀 겨울 코디', '시티보이 코디', '옥스퍼드 셔츠 원단', '셀비지 데님이란', '캐시미어 고르는 법']

/** Two ways to start a piece — write a topic now, or keep topics in the pool for Telegram's /post — and the pieces made so far. */
export function ExplainerListPage() {
  const navigate = useNavigate()
  const [topic, setTopic] = useState('')
  const [garmentId, setGarmentId] = useState('')
  const [photos, setPhotos] = useState(14)
  const [tab, setTab] = useState<'write' | 'pool'>('write')
  const recent = useQuery({ queryKey: ['explainers'], queryFn: () => api<ExplainerView[]>('/explainers') })
  const garments = useQuery({ queryKey: ['garments', 'confirmed'], queryFn: () => api<GarmentView[]>('/garments') })
  const create = useMutation({
    mutationFn: () => postJson<ExplainerView>('/explainers', { topic: topic.trim(), garmentId: garmentId || null, write: true, photos }),
    onSuccess: (data) => navigate(`/explainers/${data.id}`),
  })
  const choices = (garments.data ?? []).filter((g) => g.status === 'ACTIVE' && g.ownership === 'OWNED')

  return (
    <Page title="코디·옷 정보">
      <div className={styles.tabs} role="tablist">
        <button role="tab" aria-selected={tab === 'write'} className={tab === 'write' ? styles.on : undefined} onClick={() => setTab('write')}>직접 만들기</button>
        <button role="tab" aria-selected={tab === 'pool'} className={tab === 'pool' ? styles.on : undefined} onClick={() => setTab('pool')}>주제 모아 두기</button>
      </div>
      <div className={styles.layout}>
        {tab === 'pool' ? <AutoPiecesCard /> : <form className={ui.card} onSubmit={(e) => { e.preventDefault(); create.mutate() }}>
          <h2 className={styles.h2}>새로 만들기</h2>
          <label className={ui.field}>주제
            <input value={topic} onChange={(e) => setTopic(e.target.value)} maxLength={200} required placeholder="예: 아메카지 코디, 트윌과 헤링본의 차이" />
          </label>
          <div className={styles.examples} aria-label="주제 예시">
            {EXAMPLES.map((example) => <button type="button" key={example} onClick={() => setTopic(example)}>{example}</button>)}
          </div>
          <label className={ui.field}>내 옷장에서 고르기 (선택)
            <select value={garmentId} onChange={(e) => setGarmentId(e.target.value)}>
              <option value="">옷 선택 안 함</option>
              {choices.map((g) => <option key={g.id} value={g.id}>{g.displayName}</option>)}
            </select>
          </label>
          <label className={ui.field}>AI 사진 (모델 컷·디테일·원단. 직접 보고 골라요)
            <select value={photos} onChange={(e) => setPhotos(Number(e.target.value))}>
              <option value={16}>16장까지</option>
              <option value={14}>거의 모든 장 (추천)</option>
              <option value={8}>8장까지</option>
              <option value={4}>4장까지</option>
              <option value={0}>사진 없이</option>
            </select>
          </label>
          <button className={`${ui.button} ${ui.wide}`} disabled={!topic.trim() || create.isPending}>{create.isPending ? '시작하는 중…' : '원고 쓰기'}</button>
          <p className={styles.hint}>AI가 원고를 쓰고 다른 AI가 사실을 확인해요. 사진이 많을수록 ChatGPT 한도를 더 써요 (첫 편에서 실제 사용량을 재요).</p>
          {create.isError && <p className={ui.error}>{errorText(create.error)}</p>}
        </form>}
        <section className={ui.card}>
          <h2 className={styles.h2}>만든 글</h2>
          {recent.isError && <p className={ui.error}>{errorText(recent.error)}</p>}
          {recent.data?.length === 0 && <p className={styles.hint}>아직 없어요. 왼쪽에서 주제를 적어 시작해 보세요.</p>}
          <ul className={styles.list}>{recent.data?.map((item) => (
            <li key={item.id}><Link to={`/explainers/${item.id}`}>
              <strong>{item.manuscript?.titleKo || item.topic}</strong>
              <span className={styles.meta}>
                <span className={`${styles.status} ${item.status === 'REVIEW' ? styles.todo : ''}`}>{STATUS_KO[item.status ?? ''] ?? item.status}</span>
                {item.updatedAt ? new Date(item.updatedAt).toLocaleDateString('ko-KR') : ''}
              </span>
            </Link></li>
          ))}</ul>
        </section>
      </div>
    </Page>
  )
}
