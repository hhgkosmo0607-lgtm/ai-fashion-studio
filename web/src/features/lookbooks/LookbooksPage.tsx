import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { api, type LookbookView } from '../../api/client'
import { Page } from '../../components/Page'
import ui from '../../components/ui.module.css'
import styles from './LookbooksPage.module.css'

/** Where each lookbook stands and which wizard step opens it. */
const STATUS: Record<string, [string, string]> = {
  DRAFT: ['분석 확인 전', 'analysis'],
  ANALYZING: ['분석 중', 'analysis'],
  STYLING: ['코디 고르는 중', 'styling'],
  OUTFITS_APPROVED: ['모델 고르기', 'generation'],
  MODEL_READY: ['이미지 생성 전', 'generation'],
  GENERATING: ['이미지 생성 중', 'generation'],
  REVIEW: ['사진 고르기', 'generation'],
  COMPOSED: ['편집 중', 'editor'],
  EXPORTED: ['완성', 'results'],
}

/** The lookbook area: start a new one, or open one made before (newest first). */
export function LookbooksPage() {
  const lookbooks = useQuery({ queryKey: ['lookbooks'], queryFn: () => api<LookbookView[]>('/lookbooks') })
  const list = [...(lookbooks.data ?? [])].sort((a, b) => (b.updatedAt ?? b.createdAt ?? '').localeCompare(a.updatedAt ?? a.createdAt ?? ''))
  return (
    <Page title="룩북">
      <div className={ui.stack}>
        <Link to="/lookbooks/new" className={styles.start}>
          <strong>새 룩북 만들기</strong>
          <span>옷 사진 한 장 → 코디 6개, 캐러셀 16장, 릴스</span>
        </Link>
        <section className={ui.card}>
          <h2 className={styles.h2}>만든 룩북</h2>
          {!lookbooks.isPending && list.length === 0 && <p className={styles.hint}>아직 없어요. 위에서 시작해 보세요.</p>}
          <ul className={styles.list}>
            {list.map((l) => {
              const [label, step] = STATUS[l.status ?? 'DRAFT'] ?? ['', 'analysis']
              return (
                <li key={l.id}>
                  <Link to={`/lookbooks/${l.id}/${step}`}>
                    <strong>{l.title ?? '룩북'}</strong>
                    <span className={styles.meta}>
                      <span className={`${styles.status} ${l.status === 'EXPORTED' ? '' : styles.todo}`}>{label}</span>
                      {new Date(l.updatedAt ?? l.createdAt ?? '').toLocaleDateString('ko-KR')}
                    </span>
                  </Link>
                </li>
              )
            })}
          </ul>
        </section>
      </div>
    </Page>
  )
}
