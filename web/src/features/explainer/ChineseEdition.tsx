import { useState } from 'react'
import type { ExportView } from '../../api/client'
import { SaveButton } from '../../components/ExportResults'
import { SlideViewer } from '../../components/SlideViewer'
import ui from '../../components/ui.module.css'
import type { TranslationView } from './types'
import styles from './ExplainerPage.module.css'

type FileInfo = { name: string; url: string }

/**
 * The Simplified Chinese edition for Xiaohongshu: translated automatically after approval, rendered with the same
 * photos. Shows where it stands, the carousel once rendered, and the Chinese caption to copy.
 */
export function ChineseEdition({ translation, carousel, busy, onTranslate, onRender }: {
  translation?: TranslationView
  carousel?: ExportView
  busy: boolean
  onTranslate: () => void
  onRender: () => void
}) {
  const [copied, setCopied] = useState(false)
  const status = translation?.status ?? 'NONE'
  const files = (carousel?.files ?? []) as FileInfo[]
  const slides = files.filter((f) => f.name.endsWith('.jpg')).sort((a, b) => a.name.localeCompare(b.name))
  const zip = files.find((f) => f.name.endsWith('.zip'))
  const caption = translation?.manuscript?.caption
  const rendering = carousel?.status === 'QUEUED' || carousel?.status === 'RENDERING'
  return (
    <section className={ui.card} aria-label="중국어판">
      <h2 className={styles.zhTitle}>중국어판 (샤오홍슈){slides.length > 0 && ` · ${slides.length}장`}</h2>
      {status === 'PENDING' && <p className={ui.notice}>중국어로 옮기는 중이에요. ChatGPT 한도가 차 있으면 풀릴 때까지 기다려요.</p>}
      {status === 'FAILED' && <p className={ui.error}>번역에 실패했어요. {translation?.failure}</p>}
      {status === 'STALE' && <p className={ui.notice}>한국어 원고가 바뀌어서 중국어판을 다시 만들어야 해요.</p>}
      {['NONE', 'FAILED', 'STALE'].includes(status) &&
        <button className={`${ui.button} ${ui.wide}`} disabled={busy} onClick={onTranslate}>중국어로 번역하기</button>}
      {status === 'READY' && <>
        {rendering && <p className={ui.notice}>캐러셀을 만드는 중… (약 30초)</p>}
        {carousel?.status === 'FAILED' && <p className={ui.error}>렌더에 실패했어요: {carousel.error}</p>}
        {carousel?.status === 'READY' && <>
          <SlideViewer slides={slides} />
          <SaveButton files={slides} label={`사진 ${slides.length}장 저장 / 공유`} />
          {zip && <a className={`${ui.secondary} ${ui.wide} ${styles.zhLink}`} href={zip.url} download>ZIP으로 받기</a>}
        </>}
        {!rendering && <button className={`${carousel?.status === 'READY' ? ui.secondary : ui.button} ${ui.wide}`} disabled={busy} onClick={onRender}>
          {carousel?.status === 'READY' ? '중국어 캐러셀 다시 만들기' : '중국어 캐러셀 만들기'}
        </button>}
        {caption && <div className={styles.zhCaption}>
          <p lang="zh-CN">{caption}</p>
          <button className={ui.secondary} onClick={() => { navigator.clipboard?.writeText(caption); setCopied(true) }}>{copied ? '복사됨' : '중국어 캡션 복사'}</button>
        </div>}
      </>}
    </section>
  )
}
