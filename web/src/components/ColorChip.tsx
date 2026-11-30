import ui from './ui.module.css'

export function ColorChip({ hex, label }: { hex?: string; label?: string }) {
  return (
    <span className={ui.chip}>
      <span className={ui.swatch} style={{ background: hex }} />
      {label ?? hex}
    </span>
  )
}
