import styles from './StepBar.module.css'

export const WIZARD_STEPS = ['업로드', '분석 확인', '코디', '생성', '편집', '결과'] as const

export function StepBar({ current }: { current: number }) {
  return (
    <ol className={styles.bar} aria-label="진행 단계">
      {WIZARD_STEPS.map((label, i) => (
        <li
          key={label}
          className={i === current ? styles.current : i < current ? styles.done : undefined}
          aria-current={i === current ? 'step' : undefined}
        >
          <span className={styles.dot} />
          <span className={styles.label}>{label}</span>
        </li>
      ))}
    </ol>
  )
}
