import { useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import type { ExportView } from '../api/client'
import { SlideViewer } from './SlideViewer'
import ui from './ui.module.css'
import styles from './ExportResults.module.css'

type FileInfo = { name: string; url: string }

/** Carousel and reel results with make / remake buttons, shared by lookbooks and explainers. */
export function ExportResults({ exports, onStart, busy }: {
  exports: ExportView[] | undefined
  onStart: (kind: 'CAROUSEL' | 'REEL') => void
  busy: boolean
}) {
  const latest = (kind: string) => exports?.find((e) => e.kind === kind)
  const carousel = latest('CAROUSEL')
  const reel = latest('REEL')
  const files = (e?: ExportView) => (e?.files ?? []) as FileInfo[]
  const slides = files(carousel).filter((f) => f.name.endsWith('.jpg')).sort((a, b) => a.name.localeCompare(b.name))
  const zip = files(carousel).find((f) => f.name.endsWith('.zip'))
  const mp4 = files(reel).find((f) => f.name.endsWith('.mp4'))
  return (
    <>
      <section className={ui.card}>
        <h2 className={styles.h2}>인스타그램 캐러셀{slides.length > 0 && ` (${slides.length}장)`}</h2>
        <Status e={carousel} onStart={() => onStart('CAROUSEL')} busy={busy} label="캐러셀 만들기" />
        {carousel?.status === 'READY' && (
          <>
            <SlideViewer slides={slides} />
            <SaveButton files={slides} label={`사진 ${slides.length}장 저장 / 공유`} />
            {zip && <a className={`${ui.secondary} ${ui.wide} ${styles.link}`} href={zip.url} download>ZIP으로 받기</a>}
          </>
        )}
      </section>
      <section className={ui.card}>
        <h2 className={styles.h2}>릴스 영상 (게시글을 이어 붙인 약 30초)</h2>
        <Status e={reel} onStart={() => onStart('REEL')} busy={busy} label="릴스 만들기" />
        {reel?.status === 'READY' && mp4 && (
          <>
            <video className={styles.video} src={mp4.url} controls playsInline muted loop />
            <SaveButton files={[mp4]} label="영상 저장 / 공유" />
          </>
        )}
      </section>
    </>
  )
}

function Status({ e, onStart, busy, label }: { e?: ExportView; onStart: () => void; busy: boolean; label: string }) {
  if (e?.status === 'QUEUED' || e?.status === 'RENDERING') {
    return <p className={ui.notice}>만드는 중… (캐러셀 약 30초, 릴스 약 1–2분)</p>
  }
  return (
    <>
      {e?.status === 'FAILED' && <p className={ui.error}>실패했어요: {gateText(e.error)}</p>}
      <button className={`${e?.status === 'READY' ? ui.secondary : ui.button} ${ui.wide}`} disabled={busy} onClick={onStart}>
        {e?.status === 'READY' ? '다시 만들기' : label}
      </button>
    </>
  )
}

class SaveFailed extends Error {
  readonly status: number

  constructor(status: number) {
    super(`save failed: ${status}`)
    this.status = status
  }
}

export function SaveButton({ files, label }: { files: FileInfo[]; label: string }) {
  const [msg, setMsg] = useState<string>()
  const queryClient = useQueryClient()
  const save = async () => {
    try {
      // a refused download used to be saved as the .jpg itself (the 401 page as a photo)
      const blobs = await Promise.all(files.map(async (f) => {
        const res = await fetch(f.url, { credentials: 'same-origin' })
        if (!res.ok) throw new SaveFailed(res.status)
        return new File([await res.blob()], f.name, { type: f.name.endsWith('.mp4') ? 'video/mp4' : 'image/jpeg' })
      }))
      if (navigator.canShare?.({ files: blobs })) {
        await navigator.share({ files: blobs })
        return
      }
      for (const b of blobs) {
        const a = document.createElement('a')
        a.href = URL.createObjectURL(b)
        a.download = b.name
        a.click()
      }
      setMsg('다운로드했어요.')
    } catch (e) {
      if (e instanceof SaveFailed && e.status === 401) {
        setMsg('로그인이 끝났어요. 다시 잠금을 풀고 저장해 주세요.')
        queryClient.invalidateQueries({ queryKey: ['auth'] })
      } else if ((e as Error).name !== 'AbortError') {
        setMsg('저장하지 못했어요.')
      }
    }
  }
  return (
    <>
      <button className={`${ui.button} ${ui.wide}`} onClick={save}>{label}</button>
      {msg && <p className={styles.note}>{msg}</p>}
    </>
  )
}

// render gate codes (QUALITY-GATES §4) in words the editor can act on
const GATE_KO: Record<string, string> = {
  TEXT_OVERFLOW: '글자가 칸을 넘쳐요', BOX_OVERFLOW: '글 상자가 넘쳐요', TEXT_OUTSIDE: '글자가 화면 밖으로 나가요',
  TEXT_TOO_SMALL: '글자가 너무 작아요', FONT_MISSING: '글꼴을 불러오지 못했어요',
}

export function gateText(error?: string) {
  if (!error) return ''
  const words = error
    .replace(/\b(slide|scene) (\d+)/g, (_, kind: string, n: string) => `${kind === 'slide' ? '슬라이드' : '장면'} ${n}`)
    .replace(/\b([A-Z_]{6,})\b/g, (code: string) => GATE_KO[code] ?? code)
  return Object.keys(GATE_KO).some((c) => error.includes(c)) ? `${words} — 편집 화면에서 글을 줄여 주세요.` : words
}
