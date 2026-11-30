import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { api, apiOrNull, type LookbookView } from '../../api/client'
import { Page } from '../../components/Page'
import styles from './DashboardPage.module.css'

const LOOKBOOK_KO: Record<string, string> = {
  DRAFT: '시작', ANALYZING: '옷 분석', STYLING: '코디 추천', OUTFITS_APPROVED: '모델 준비', MODEL_READY: '사진 준비',
  GENERATING: '사진 만드는 중', REVIEW: '사진 고르기', COMPOSED: '편집', EXPORTED: '완성',
}
const EXPLAINER_KO: Record<string, string> = {
  DRAFT: '초안', WRITING: '원고 작성 중', VERIFYING: '검증 중', REVIEW: '검토', APPROVED: '완성', FAILED: '실패',
}

type Work = { key: string; kind: '룩북' | '옷 정보'; title: string; status: string; to: string; at: string }
type ExplainerSummary = { id: string; topic: string; status: string; updatedAt: string; manuscript?: { titleKo?: string } }

/** Home: start one of the two products, pick up recent work, see the ChatGPT quota. */
export function DashboardPage() {
  const quota = useQuery({
    queryKey: ['codex', 'usage'],
    queryFn: () => apiOrNull<Quota>('/codex/usage'),
    refetchInterval: 60_000,
  })
  const lookbooks = useQuery({ queryKey: ['lookbooks'], queryFn: () => api<LookbookView[]>('/lookbooks') })
  const explainers = useQuery({ queryKey: ['explainers'], queryFn: () => api<ExplainerSummary[]>('/explainers') })
  const work: Work[] = [
    ...(lookbooks.data ?? []).map((l) => ({
      key: `l-${l.id}`, kind: '룩북' as const, title: l.title ?? '룩북', status: LOOKBOOK_KO[l.status ?? ''] ?? '',
      to: `/lookbooks/${l.id}/${nextStep(l.status)}`, at: l.updatedAt ?? l.createdAt ?? '',
    })),
    ...(explainers.data ?? []).map((e) => ({
      key: `e-${e.id}`, kind: '옷 정보' as const, title: e.manuscript?.titleKo || e.topic, status: EXPLAINER_KO[e.status] ?? '',
      to: `/explainers/${e.id}`, at: e.updatedAt,
    })),
  ].sort((a, b) => b.at.localeCompare(a.at)).slice(0, 8)

  return (
    <Page title="오늘의 스튜디오">
      <div className={styles.starts}>
        <Link to="/lookbooks/new" className={styles.start}>
          <strong>새 룩북</strong>
          <span>옷 사진 한 장 → 코디 6개, 캐러셀 16장, 릴스</span>
          <em>한도 약 25–30%</em>
        </Link>
        <Link to="/explainers" className={`${styles.start} ${styles.alt}`}>
          <strong>코디·옷 정보 글</strong>
          <span>주제만 적으면 코디 여러 벌이나 소재·역사 설명 캐러셀</span>
          <em>한도 약 7–20%</em>
        </Link>
      </div>
      <div className={styles.columns}>
        <section className={styles.card} aria-label="최근 작업">
          <h2>최근 작업</h2>
          {work.length === 0 && <p className={styles.muted}>아직 만든 게 없어요. 위에서 시작해 보세요.</p>}
          <ul className={styles.recent}>
            {work.map((w) => (
              <li key={w.key}>
                <Link to={w.to}>
                  <span className={styles.kind}>{w.kind}</span>
                  <span className={styles.title}>{w.title}</span>
                  <span className={styles.status}>{w.status}</span>
                </Link>
              </li>
            ))}
          </ul>
        </section>
        <section className={styles.card} aria-label="ChatGPT 한도">
          <h2>ChatGPT 구독 한도</h2>
          {quota.data ? (
            <>
              <Meter label="5시간" percent={quota.data.fiveHourPercent} resets={quota.data.fiveHourResetsAt} />
              <Meter label="이번 주" percent={quota.data.weeklyPercent} resets={quota.data.weeklyResetsAt} />
            </>
          ) : (
            <p className={styles.muted}>아직 사용 기록이 없어요.</p>
          )}
          <p className={styles.muted}>구독 안에서만 써서 추가 요금은 없어요. 한도가 차면 작업이 기다렸다가 자동으로 이어져요.</p>
        </section>
      </div>
    </Page>
  )
}

type Quota = { fiveHourPercent: number; fiveHourResetsAt: string; weeklyPercent: number; weeklyResetsAt: string }

function Meter({ label, percent, resets }: { label: string; percent: number; resets: string }) {
  const time = new Date(resets).toLocaleString('ko-KR', { weekday: 'short', hour: '2-digit', minute: '2-digit' })
  return (
    <div className={styles.meter}>
      <div className={styles.meterHead}>
        <span>{label}</span>
        <span>
          {Math.round(percent)}% · {time} 초기화
        </span>
      </div>
      <div className={styles.bar}>
        <div style={{ width: `${Math.min(100, percent)}%` }} />
      </div>
    </div>
  )
}

function nextStep(status?: string) {
  switch (status) {
    case 'DRAFT':
    case 'ANALYZING':
      return 'analysis'
    case 'STYLING':
      return 'styling'
    case 'COMPOSED':
      return 'editor'
    case 'EXPORTED':
      return 'results'
    default:
      return 'generation'
  }
}
