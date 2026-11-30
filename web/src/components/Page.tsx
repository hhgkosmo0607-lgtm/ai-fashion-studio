import type { ReactNode } from 'react'
import styles from './Page.module.css'
import { StepBar } from './StepBar'

export function Page({ title, step, children }: { title: string; step?: number; children?: ReactNode }) {
  return (
    <section className={styles.page}>
      {step !== undefined && <StepBar current={step} />}
      <h1 className={styles.title}>{title}</h1>
      {children}
    </section>
  )
}

export function Placeholder({ phase }: { phase: number }) {
  return <p className={styles.placeholder}>Phase {phase}에서 만들 화면입니다.</p>
}
