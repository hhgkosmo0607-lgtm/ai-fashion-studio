import { describe, expect, it } from 'vitest'
import { routes } from './routes'

describe('routes', () => {
  it('has every screen once (lookbook list and wizard, explainers, wardrobe)', () => {
    const paths = routes[0].children.map((r) => r.path)
    expect(paths).toHaveLength(11)
    expect(new Set(paths).size).toBe(11)
  })
})
