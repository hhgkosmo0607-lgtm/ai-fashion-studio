import { useMutation, useQuery } from '@tanstack/react-query'
import { useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router'
import { api, errorText, imageUrl, postJson, uploadGarment, type GarmentView, type LookbookView, type PresetView } from '../../api/client'
import { Page } from '../../components/Page'
import ui from '../../components/ui.module.css'
import styles from './NewLookbookPage.module.css'

type Gender = 'MALE' | 'FEMALE' | 'UNISEX'
const GENDERS: [Gender, string][] = [['MALE', '남성'], ['FEMALE', '여성'], ['UNISEX', '남녀 함께']]

/** Pick a garment (new photo or from the wardrobe) on the left, the mood and model on the right, then start. */
export function NewLookbookPage() {
  const navigate = useNavigate()
  const [file, setFile] = useState<File>()
  const [ownership, setOwnership] = useState<'OWNED' | 'WISHLIST'>('WISHLIST')
  const [picked, setPicked] = useState<string>()
  const [preset, setPreset] = useState('CLASSIC_HERITAGE')
  const [gender, setGender] = useState<Gender>('MALE')
  const presets = useQuery({ queryKey: ['presets'], queryFn: () => api<PresetView[]>('/style-presets') })
  const garments = useQuery({ queryKey: ['garments'], queryFn: () => api<GarmentView[]>('/garments') })
  const preview = useMemo(() => (file ? URL.createObjectURL(file) : undefined), [file])
  useEffect(() => () => { if (preview) URL.revokeObjectURL(preview) }, [preview])
  const pickedGarment = garments.data?.find((g) => g.id === picked)

  const start = useMutation({
    mutationFn: async () => {
      const anchorGarmentId = picked ?? (await uploadGarment(file!, ownership)).garment!.id
      return postJson<LookbookView>('/lookbooks', { anchorGarmentId, stylePreset: preset, genderMode: gender })
    },
    onSuccess: (lookbook) => navigate(`/lookbooks/${lookbook.id}/analysis`),
  })
  const choose = (next?: File) => { if (next) { setFile(next); setPicked(undefined) } }

  return (
    <Page title="새 룩북 만들기" step={0}>
      <div className={styles.layout}>
        <div className={ui.stack}>
          <label className={styles.drop} onDragOver={(e) => e.preventDefault()}
            onDrop={(e) => { e.preventDefault(); choose(e.dataTransfer.files?.[0]) }}>
            {preview ? <img src={preview} alt="고른 옷 사진" />
              : pickedGarment ? <img src={imageUrl(pickedGarment.primaryImageId)} alt={pickedGarment.displayName} />
              : <span className={styles.dropText}><strong>옷 사진 올리기</strong>눌러서 고르거나 여기로 끌어 놓기<br />쇼핑몰 캡처, 상품 사진 모두 돼요</span>}
            <input type="file" accept="image/*" onChange={(e) => choose(e.target.files?.[0])} />
          </label>
          {file && (
            <div className={styles.segment} role="radiogroup" aria-label="소유 여부">
              {(['WISHLIST', 'OWNED'] as const).map((o) => (
                <button type="button" key={o} role="radio" aria-checked={ownership === o}
                  className={ownership === o ? styles.on : undefined} onClick={() => setOwnership(o)}>
                  {o === 'OWNED' ? '내 옷' : '관심 상품'}
                </button>
              ))}
            </div>
          )}
          {!!garments.data?.length && (
            <section>
              <h2 className={styles.h2}>또는 옷장에서 고르기</h2>
              <div className={styles.strip}>
                {garments.data.map((g) => (
                  <button type="button" key={g.id} title={g.displayName} aria-pressed={picked === g.id}
                    className={picked === g.id ? styles.thumbOn : styles.thumb}
                    onClick={() => { setPicked(g.id); setFile(undefined) }}>
                    <img src={imageUrl(g.primaryImageId)} alt={g.displayName} loading="lazy" />
                  </button>
                ))}
              </div>
            </section>
          )}
        </div>

        <div className={`${ui.card} ${styles.options}`}>
          <h2 className={styles.h2}>분위기</h2>
          <div className={styles.chips} role="radiogroup" aria-label="분위기">
            {presets.data?.map((p) => (
              <button type="button" key={p.key} role="radio" aria-checked={preset === p.key}
                className={preset === p.key ? styles.on : undefined} onClick={() => setPreset(p.key!)}>{p.labelKo}</button>
            ))}
          </div>
          <h2 className={styles.h2}>모델</h2>
          <div className={styles.segment} role="radiogroup" aria-label="모델">
            {GENDERS.map(([value, label]) => (
              <button type="button" key={value} role="radio" aria-checked={gender === value}
                className={gender === value ? styles.on : undefined} onClick={() => setGender(value)}>{label}</button>
            ))}
          </div>
          {start.isError && <p className={ui.error}>{errorText(start.error)}</p>}
          <button className={`${ui.button} ${ui.wide}`} disabled={(!file && !picked) || start.isPending} onClick={() => start.mutate()}>
            {start.isPending ? '올리는 중…' : '다음: 옷 분석'}
          </button>
          <p className={styles.hint}>{!file && !picked ? '먼저 옷을 골라 주세요.' : '다음 화면에서 AI가 읽은 옷 정보를 확인하고 고칠 수 있어요.'}</p>
        </div>
      </div>
    </Page>
  )
}
