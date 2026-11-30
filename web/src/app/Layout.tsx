import { useEffect, useState } from 'react'
import { NavLink, Outlet, useLocation } from 'react-router'
import styles from './Layout.module.css'
import { QuotaNotice } from './QuotaNotice'

// every entry is an area of the same level (user 2026-11-20: "메뉴를 같은 층위로"): the two kinds of things to make
// and the wardrobe. Starting something new is a button inside its area; the topic pool is a tab of the pieces area,
// because it is only another way to start the same kind of piece (user: "겹치는 거 아닌가").
const TABS = [
  { to: '/', label: '홈', end: true },
  { to: '/lookbooks', label: '룩북' },
  { to: '/explainers', label: '코디·옷 정보' },
  { to: '/wardrobe', label: '옷장' },
]

/**
 * The menu is always on the left (user 2026-11-20: "메뉴는 다 왼쪽으로"): a fixed column from tablet width up, and on
 * a phone a drawer that slides in from the left when ☰ is pressed. There is no bottom tab bar.
 */
export function Layout() {
  const [open, setOpen] = useState(false)
  const location = useLocation()
  // choosing a page closes the drawer
  useEffect(() => setOpen(false), [location.pathname])
  useEffect(() => {
    if (!open) return
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && setOpen(false)
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [open])

  return (
    <div className={styles.shell}>
      <header className={styles.header}>
        <button className={styles.menuButton} onClick={() => setOpen(true)} aria-label="메뉴 열기" aria-expanded={open}>☰</button>
        <span>AI Fashion Studio</span>
      </header>
      {open && <button className={styles.backdrop} onClick={() => setOpen(false)} aria-label="메뉴 닫기" />}
      <nav className={`${styles.menu} ${open ? styles.open : ''}`} aria-label="주요 메뉴">
        <span className={styles.brand}>AI Fashion Studio</span>
        {TABS.map((t) => (
          <NavLink key={t.to} to={t.to} end={t.end} className={({ isActive }) => (isActive ? styles.active : undefined)}>
            {t.label}
          </NavLink>
        ))}
      </nav>
      <main className={styles.main}>
        <QuotaNotice />
        <Outlet />
      </main>
    </div>
  )
}
