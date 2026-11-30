import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { api, errorText, imageUrl, postJson, uploadGarment, type GarmentView } from '../../api/client'
import { Page } from '../../components/Page'
import ui from '../../components/ui.module.css'
import { SizeChartPanel } from './SizeChartPanel'
import styles from './WardrobePage.module.css'

type Filter = 'ALL' | 'OWNED' | 'WISHLIST'

/** A grid of garments. Clicking one opens its panel (beside the grid on wide screens): move, archive, sizes. */
export function WardrobePage() {
  const queryClient = useQueryClient()
  const [filter, setFilter] = useState<Filter>('ALL')
  const [openId, setOpenId] = useState<string | null>(null)
  const garments = useQuery({
    queryKey: ['garments', filter],
    queryFn: () => api<GarmentView[]>(`/garments${filter === 'ALL' ? '' : `?ownership=${filter}`}`),
  })
  const refresh = () => queryClient.invalidateQueries({ queryKey: ['garments'] })
  const upload = useMutation({ mutationFn: (file: File) => uploadGarment(file, 'OWNED'), onSuccess: refresh })
  const toggle = useMutation({
    mutationFn: (g: GarmentView) =>
      postJson(`/garments/${g.id}`, { ownership: g.ownership === 'OWNED' ? 'WISHLIST' : 'OWNED' }, 'PATCH'),
    onSuccess: refresh,
  })
  const archive = useMutation({
    mutationFn: (g: GarmentView) => postJson(`/garments/${g.id}/archive`, {}),
    onSuccess: () => { setOpenId(null); refresh() },
  })
  const open = garments.data?.find((g) => g.id === openId)

  function select(id: string) {
    setOpenId(openId === id ? null : id)
    if (window.matchMedia('(max-width: 899px)').matches) window.scrollTo({ top: 0, behavior: 'smooth' })
  }

  return (
    <Page title="내 옷장">
      <div className={styles.toolbar}>
        <div className={styles.filter} role="tablist" aria-label="보기">
          {(['ALL', 'OWNED', 'WISHLIST'] as const).map((f) => (
            <button key={f} role="tab" aria-selected={filter === f} className={filter === f ? styles.on : undefined} onClick={() => setFilter(f)}>
              {{ ALL: '전체', OWNED: '내 옷', WISHLIST: '관심 상품' }[f]}
            </button>
          ))}
        </div>
        <label className={`${ui.button} ${styles.add}`}>
          {upload.isPending ? '올리는 중…' : '+ 옷 추가'}
          <input type="file" accept="image/*" onChange={(e) => e.target.files?.[0] && upload.mutate(e.target.files[0])} />
        </label>
      </div>
      {upload.isError && <p className={ui.error}>{errorText(upload.error)}</p>}
      <div className={`${styles.layout} ${open ? styles.withPanel : ''}`}>
        {open && (
          <aside className={`${ui.card} ${styles.panel}`} aria-label={`${open.displayName} 자세히`}>
            <div className={styles.panelHead}>
              <img src={imageUrl(open.primaryImageId)} alt="" />
              <div>
                <h2>{open.displayName}</h2>
                <p>{open.status === 'DRAFT' ? '분석 확인 전' : open.ownership === 'OWNED' ? '내 옷' : '관심 상품'}</p>
                <div className={ui.row}>
                  <button className={ui.secondary} disabled={toggle.isPending} onClick={() => toggle.mutate(open)}>
                    {open.ownership === 'OWNED' ? '관심 상품으로' : '내 옷으로'}
                  </button>
                  <button className={ui.secondary} disabled={archive.isPending} onClick={() => confirm('보관함으로 옮길까요?') && archive.mutate(open)}>보관</button>
                </div>
              </div>
              <button className={styles.close} onClick={() => setOpenId(null)} aria-label="닫기">×</button>
            </div>
            <h3 className={styles.sizeTitle}>사이즈</h3>
            <SizeChartPanel key={open.id} garmentId={open.id!} />
          </aside>
        )}
        <div>
          {garments.data?.length === 0 && <p className={ui.notice}>아직 옷이 없어요. 위의 [+ 옷 추가]로 사진을 올려 보세요.</p>}
          <div className={styles.grid}>
            {garments.data?.map((g) => (
              <button key={g.id} className={`${styles.item} ${g.id === openId ? styles.selected : ''}`} onClick={() => select(g.id!)}
                aria-pressed={g.id === openId}>
                <img src={imageUrl(g.primaryImageId)} alt="" loading="lazy" />
                <span className={styles.caption}>
                  <strong>{g.displayName}</strong>
                  <span>{g.status === 'DRAFT' ? '분석 확인 전' : g.ownership === 'OWNED' ? '내 옷' : '관심 상품'}</span>
                </span>
              </button>
            ))}
          </div>
        </div>
      </div>
    </Page>
  )
}
