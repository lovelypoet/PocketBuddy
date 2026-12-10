import { fireEvent, render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it } from 'vitest'
import App from './App'

describe('PocketBuddy Web PWA', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  it('opens on login-first Auth screen and supports offline workspace entry + quick add', () => {
    render(<App />)

    expect(screen.getByText('PocketBuddy')).toBeInTheDocument()
    expect(screen.getByText(/Đăng nhập để đồng bộ/i)).toBeInTheDocument()

    // Enter offline workspace
    fireEvent.click(screen.getByRole('button', { name: /Dùng thử ngoại tuyến/i }))

    // Lands directly on Today ledger
    expect(screen.getByText(/Chi tiêu hôm nay/i)).toBeInTheDocument()

    // Type quick-add expense and save
    const quickInput = screen.getByPlaceholderText(/Phở 55k/i)
    fireEvent.change(quickInput, { target: { value: 'Cà phê 35k' } })
    fireEvent.click(screen.getByRole('button', { name: /Lưu ngay/i }))

    expect(screen.getByText('Cà phê')).toBeInTheDocument()
    expect(screen.getAllByText(/35\.000đ/).length).toBeGreaterThan(0)
  })
})
