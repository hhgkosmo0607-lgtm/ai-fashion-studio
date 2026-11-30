import { useCallback, useEffect, useRef, useState } from 'react'
import styles from './SlideViewer.module.css'

type Slide = { name: string; url: string }

/**
 * The carousel the way Instagram shows it: a grid (wide screens) or swipe row (phones) to see it all, and a large
 * viewer with side arrows, a thumbnail strip to jump, ← → / Esc keys, swipe, and saving the current page.
 */
export function SlideViewer({ slides }: { slides: Slide[] }) {
  const [open, setOpen] = useState<number | null>(null)
  const close = useCallback(() => setOpen(null), [])
  const move = useCallback(
    (step: number) => setOpen((i) => (i === null ? i : (i + step + slides.length) % slides.length)),
    [slides.length],
  )
  const strip = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (open === null) return
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'ArrowRight') move(1)
      else if (e.key === 'ArrowLeft') move(-1)
      else if (e.key === 'Escape') close()
    }
    window.addEventListener('keydown', onKey)
    // the page behind must not scroll while the viewer is open
    const overflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    return () => {
      window.removeEventListener('keydown', onKey)
      document.body.style.overflow = overflow
    }
  }, [open, move, close])

  useEffect(() => {
    strip.current?.querySelector(`[data-index="${open}"]`)?.scrollIntoView?.({ block: 'nearest', inline: 'center' })
  }, [open])

  const [touchX, setTouchX] = useState<number | null>(null)
  const current = open === null ? null : slides[open]

  return (
    <>
      <div className={styles.grid}>
        {slides.map((s, i) => (
          <button key={s.name} className={styles.thumb} onClick={() => setOpen(i)} aria-label={`${i + 1}번째 장 크게 보기`}>
            <img src={s.url} alt={s.name} loading="lazy" />
            <span className={styles.number}>{i + 1}</span>
          </button>
        ))}
      </div>
      {current && open !== null && (
        <div className={styles.backdrop} role="dialog" aria-label="캐러셀 크게 보기" onClick={close}>
          <div className={styles.viewer} onClick={(e) => e.stopPropagation()}>
            <div className={styles.top}>
              <span>{open + 1} / {slides.length}</span>
              <a className={styles.save} href={current.url} download={current.name}>이 장 저장</a>
              <button className={styles.close} onClick={close} aria-label="닫기">✕</button>
            </div>
            <div className={styles.stage}
              onTouchStart={(e) => setTouchX(e.touches[0].clientX)}
              onTouchEnd={(e) => {
                if (touchX !== null) {
                  const dx = e.changedTouches[0].clientX - touchX
                  if (Math.abs(dx) > 40) move(dx < 0 ? 1 : -1)
                }
                setTouchX(null)
              }}>
              <button className={`${styles.arrow} ${styles.left}`} onClick={() => move(-1)} aria-label="이전 장">‹</button>
              <img className={styles.large} src={current.url} alt={current.name} />
              <button className={`${styles.arrow} ${styles.right}`} onClick={() => move(1)} aria-label="다음 장">›</button>
            </div>
            <div className={styles.strip} ref={strip}>
              {slides.map((s, i) => (
                <button key={s.name} data-index={i} className={`${styles.mini} ${i === open ? styles.active : ''}`}
                  onClick={() => setOpen(i)} aria-label={`${i + 1}번째 장으로`}>
                  <img src={s.url} alt="" loading="lazy" />
                </button>
              ))}
            </div>
          </div>
        </div>
      )}
    </>
  )
}
