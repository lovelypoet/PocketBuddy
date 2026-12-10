import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import App from './App'

describe('PocketBuddy Web PWA', () => {
  beforeEach(() => {
    localStorage.clear()
    window.history.pushState({}, '', '/')
  })

  afterEach(() => {
    cleanup()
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
    const quickInput = screen.getByPlaceholderText(/Nhập nhanh giao dịch/i)
    fireEvent.change(quickInput, { target: { value: 'Cà phê 35k' } })
    fireEvent.click(screen.getByRole('button', { name: /Lưu ngay/i }))

    expect(screen.getByText('Cà phê')).toBeInTheDocument()
    expect(screen.getAllByText(/35\.000đ/).length).toBeGreaterThan(0)
  })

  it('updates wallet current balance directly without re-subtracting past expenses', () => {
    render(<App />)

    fireEvent.click(screen.getByRole('button', { name: /Dùng thử ngoại tuyến/i }))

    // Log a 35.000đ expense first (wallet goes from 0đ to -35.000đ)
    const quickInput = screen.getByPlaceholderText(/Nhập nhanh giao dịch/i)
    fireEvent.change(quickInput, { target: { value: 'Cà phê 35k' } })
    fireEvent.click(screen.getByRole('button', { name: /Lưu ngay/i }))

    // Navigate to Wallets tab and open Edit Wallet
    const walletLinks = screen.getAllByRole('link', { name: /Ví/i })
    fireEvent.click(walletLinks[0])
    fireEvent.click(screen.getByRole('button', { name: /Sửa ví/i }))

    // Input newly recounted actual balance: 500.000đ
    const balanceInput = screen.getByDisplayValue('-35000')
    fireEvent.change(balanceInput, { target: { value: '500000' } })
    fireEvent.click(screen.getByRole('button', { name: /Lưu ví/i }))

    // Wallet balance must be EXACTLY 500.000đ (NOT 465.000đ!)
    expect(screen.getAllByText(/500\.000đ/).length).toBeGreaterThan(0)
    expect(screen.queryByText(/465\.000đ/)).not.toBeInTheDocument()
  })
})
