import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { SlideViewer } from './SlideViewer'

const slides = [1, 2, 3].map((n) => ({ name: `0${n}-ex.jpg`, url: `/f/0${n}.jpg` }))

afterEach(cleanup)

describe('SlideViewer', () => {
  it('opens a page large, moves with arrows and keys, jumps by thumbnail, closes with Esc', () => {
    render(<SlideViewer slides={slides} />)
    fireEvent.click(screen.getByRole('button', { name: '2번째 장 크게 보기' }))
    expect(screen.getByText('2 / 3')).toBeTruthy()
    fireEvent.click(screen.getByRole('button', { name: '다음 장' }))
    expect(screen.getByText('3 / 3')).toBeTruthy()
    fireEvent.keyDown(window, { key: 'ArrowRight' })
    expect(screen.getByText('1 / 3')).toBeTruthy()
    fireEvent.click(screen.getByRole('button', { name: '3번째 장으로' }))
    expect(screen.getByText('3 / 3')).toBeTruthy()
    expect(screen.getByText('이 장 저장').getAttribute('href')).toBe('/f/03.jpg')
    fireEvent.keyDown(window, { key: 'Escape' })
    expect(screen.queryByRole('dialog')).toBeNull()
  })
})
