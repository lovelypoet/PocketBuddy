import { useEffect, useState } from 'react'
import { BrowserRouter, Navigate, NavLink, Route, Routes, useLocation } from 'react-router-dom'
import {
  CalendarRange,
  Home,
  PieChart,
  Plus,
  ReceiptText,
  RefreshCw,
  Settings,
  Wallet,
  X,
} from 'lucide-react'
import { NoteImportModal } from '../components/NoteImportModal'
import { PocketFrogLogo } from '../components/PocketFrogLogo'
import { ReceiptScanModal } from '../components/ReceiptScanModal'
import { TransactionModal } from '../components/TransactionModal'
import type { QuickAddParseResult, Transaction } from '../domain/types'
import { ActivityPage } from '../pages/ActivityPage'
import { AuthPage } from '../pages/AuthPage'
import { BudgetsPage } from '../pages/BudgetsPage'
import { OverviewPage } from '../pages/OverviewPage'
import { SettingsPage } from '../pages/SettingsPage'
import { TodayPage } from '../pages/TodayPage'
import { WalletsPage } from '../pages/WalletsPage'
import { PocketBuddyProvider, usePocketBuddy } from '../state/PocketBuddyProvider'

function AppShell() {
  const location = useLocation()
  const {
    tr,
    hasEnteredApp,
    authSession,
    isCloudSyncing,
    syncCloudNow,
    toasts,
    dismissToast,
  } = usePocketBuddy()

  const [showAuthModal, setShowAuthModal] = useState(false)

  // Keep iOS Safari/PWA status-bar color synced with dark Forest vs light Canvas top edges
  useEffect(() => {
    const isDarkTop = !hasEnteredApp || showAuthModal || location.pathname === '/'
    const color = isDarkTop ? '#163C2E' : '#F5F7F6'
    const meta = document.querySelector('meta[name="theme-color"]')
    if (meta) meta.setAttribute('content', color)
  }, [hasEnteredApp, showAuthModal, location.pathname])
  const [txModalOpen, setTxModalOpen] = useState(false)
  const [editingTx, setEditingTx] = useState<Transaction | null>(null)
  const [prefillQuickAdd, setPrefillQuickAdd] = useState<QuickAddParseResult | null>(null)
  const [noteModalOpen, setNoteModalOpen] = useState(false)
  const [receiptModalOpen, setReceiptModalOpen] = useState(false)

  const openNewTransaction = () => {
    setEditingTx(null)
    setPrefillQuickAdd(null)
    setTxModalOpen(true)
  }

  const openEditTransaction = (tx: Transaction) => {
    setEditingTx(tx)
    setPrefillQuickAdd(null)
    setTxModalOpen(true)
  }

  const openEditQuickAdd = (parsed: QuickAddParseResult) => {
    setEditingTx(null)
    setPrefillQuickAdd(parsed)
    setTxModalOpen(true)
  }

  if (!hasEnteredApp) {
    return (
      <>
        <AuthPage />
        <ToastStack toasts={toasts} onDismiss={dismissToast} />
      </>
    )
  }

  if (showAuthModal) {
    return (
      <>
        <AuthPage
          canGoBack
          onBack={() => setShowAuthModal(false)}
          onSuccess={() => setShowAuthModal(false)}
        />
        <ToastStack toasts={toasts} onDismiss={dismissToast} />
      </>
    )
  }

  const navItems = [
    { to: '/', label: tr('Hôm nay', 'Today'), icon: Home, end: true },
    { to: '/overview', label: tr('Tổng quan', 'Overview'), icon: CalendarRange, end: false },
    { to: '/activity', label: tr('Giao dịch', 'Activity'), icon: ReceiptText, end: false },
    { to: '/budgets', label: tr('Ngân sách', 'Budgets'), icon: PieChart, end: false },
    { to: '/wallets', label: tr('Ví', 'Wallets'), icon: Wallet, end: false },
  ]

  return (
    <div className="min-h-dvh flex bg-[var(--bg-canvas)] text-[var(--ink-primary)]">
      {/* Desktop Left Sidebar */}
      <aside className="hidden lg:flex lg:flex-col lg:w-64 lg:fixed lg:inset-y-0 bg-[var(--bg-surface)] border-r border-[var(--border-hairline)]">
        <div className="flex items-center gap-3 px-6 py-5 border-b border-[var(--border-hairline)]">
          <PocketFrogLogo size={36} />
          <span className="text-xl font-extrabold tracking-tight text-[var(--forest-deep)]">
            PocketBuddy
          </span>
        </div>

        <nav className="flex-1 px-3 py-4 space-y-1" aria-label={tr('Điều hướng chính', 'Main navigation')}>
          {navItems.map((item) => {
            const Icon = item.icon
            return (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                className={({ isActive }) =>
                  `pb-interactive flex items-center gap-3 px-3.5 py-2.5 rounded-xl pb-body font-semibold ${
                    isActive
                      ? 'bg-[var(--accent-soft)] text-[var(--forest-deep)]'
                      : 'text-[var(--ink-muted)] hover:bg-[var(--bg-subtle)] hover:text-[var(--ink-primary)]'
                  }`
                }
              >
                <Icon size={19} />
                <span>{item.label}</span>
              </NavLink>
            )
          })}

          <NavLink
            to="/settings"
            className={({ isActive }) =>
              `pb-interactive flex items-center gap-3 px-3.5 py-2.5 rounded-xl pb-body font-semibold ${
                isActive
                  ? 'bg-[var(--accent-soft)] text-[var(--forest-deep)]'
                  : 'text-[var(--ink-muted)] hover:bg-[var(--bg-subtle)] hover:text-[var(--ink-primary)]'
              }`
            }
          >
            <Settings size={19} />
            <span>{tr('Cài đặt', 'Settings')}</span>
          </NavLink>
        </nav>

        <div className="p-4 border-t border-[var(--border-hairline)] space-y-2.5">
          <button
            type="button"
            onClick={openNewTransaction}
            className="pb-interactive w-full inline-flex items-center justify-center gap-2 py-2.5 px-4 rounded-xl bg-[var(--forest-deep)] text-white pb-sm font-semibold hover:bg-[var(--forest-mid)]"
          >
            <Plus size={18} />
            {tr('Ghi giao dịch', 'New transaction')}
          </button>

          {authSession ? (
            <button
              type="button"
              onClick={() => void syncCloudNow(false)}
              disabled={isCloudSyncing}
              className="pb-interactive w-full flex items-center justify-between px-3 py-2 rounded-xl hover:bg-[var(--bg-subtle)] pb-sm text-[var(--ink-muted)]"
            >
              <span className="truncate">{authSession.user.displayName || authSession.user.email}</span>
              <RefreshCw size={14} className={isCloudSyncing ? 'animate-spin shrink-0' : 'shrink-0'} />
            </button>
          ) : (
            <button
              type="button"
              onClick={() => setShowAuthModal(true)}
              className="pb-interactive w-full py-2 rounded-xl pb-sm font-semibold text-[var(--accent)] hover:bg-[var(--bg-subtle)]"
            >
              {tr('Đăng nhập đồng bộ Cloud', 'Sign in for Cloud Sync')}
            </button>
          )}
        </div>
      </aside>

      {/* Main Content Area */}
      <main className="flex-1 lg:pl-64 min-w-0">
        <Routes>
          <Route
            path="/"
            element={
              <TodayPage
                onOpenNewTx={openNewTransaction}
                onEditTx={openEditTransaction}
                onEditQuickAdd={openEditQuickAdd}
                onOpenNoteImport={() => setNoteModalOpen(true)}
                onOpenReceiptScan={() => setReceiptModalOpen(true)}
              />
            }
          />
          <Route path="/overview" element={<OverviewPage onEditTx={openEditTransaction} />} />
          <Route
            path="/activity"
            element={
              <ActivityPage
                onOpenNewTx={openNewTransaction}
                onEditTx={openEditTransaction}
                onOpenNoteImport={() => setNoteModalOpen(true)}
                onOpenReceiptScan={() => setReceiptModalOpen(true)}
              />
            }
          />
          <Route path="/budgets" element={<BudgetsPage />} />
          <Route path="/wallets" element={<WalletsPage />} />
          <Route path="/settings" element={<SettingsPage onOpenAuth={() => setShowAuthModal(true)} />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </main>

      {/* Minimalist Flat Mobile Bottom Navigation Bar */}
      <nav
        aria-label={tr('Thanh điều hướng', 'Bottom navigation')}
        className="lg:hidden fixed bottom-0 inset-x-0 z-30 bg-[var(--bg-surface)]/95 backdrop-blur-md border-t border-[var(--border-hairline)] pb-safe-bottom"
      >
        <div className="grid grid-cols-5 h-16 max-w-lg mx-auto">
          {navItems.map((item) => {
            const Icon = item.icon
            return (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                className={({ isActive }) =>
                  `pb-interactive flex flex-col items-center justify-center gap-0.5 px-1 ${
                    isActive ? 'text-[var(--forest-deep)] font-bold' : 'text-[var(--ink-muted)] font-medium'
                  }`
                }
              >
                {({ isActive }) => (
                  <>
                    <Icon size={20} strokeWidth={isActive ? 2.4 : 1.9} />
                    <span className="text-[13px] leading-tight whitespace-nowrap truncate max-w-full">
                      {item.label}
                    </span>
                    <span
                      className={`w-1 h-1 rounded-full ${
                        isActive ? 'bg-[var(--accent)]' : 'bg-transparent'
                      }`}
                    />
                  </>
                )}
              </NavLink>
            )
          })}
        </div>
      </nav>

      {/* Global Modals */}
      <TransactionModal
        open={txModalOpen}
        editing={editingTx}
        prefillQuickAdd={prefillQuickAdd}
        onClose={() => {
          setTxModalOpen(false)
          setEditingTx(null)
          setPrefillQuickAdd(null)
        }}
      />

      <NoteImportModal open={noteModalOpen} onClose={() => setNoteModalOpen(false)} />
      <ReceiptScanModal
        open={receiptModalOpen}
        onClose={() => setReceiptModalOpen(false)}
        onOpenAuth={() => setShowAuthModal(true)}
      />

      <ToastStack toasts={toasts} onDismiss={dismissToast} />
    </div>
  )
}

function ToastStack({
  toasts,
  onDismiss,
}: {
  toasts: Array<{ id: number; message: string; tone: 'default' | 'error' }>
  onDismiss: (id: number) => void
}) {
  if (!toasts.length) return null
  return (
    <div
      className="pb-toast-top fixed right-4 left-4 sm:left-auto sm:w-96 z-[60] flex flex-col gap-2 pointer-events-none"
      aria-live="polite"
    >
      {toasts.map((t) => (
        <div
          key={t.id}
          className={`pb-enter pointer-events-auto flex items-center justify-between gap-3 px-4 py-3 rounded-xl shadow-md pb-sm font-semibold ${
            t.tone === 'error'
              ? 'bg-[#991B1B] text-white'
              : 'bg-[var(--forest-deep)] text-white'
          }`}
        >
          <span>{t.message}</span>
          <button
            type="button"
            onClick={() => onDismiss(t.id)}
            className="p-0.5 text-white/75 hover:text-white"
            aria-label="Dismiss"
          >
            <X size={16} />
          </button>
        </div>
      ))}
    </div>
  )
}

export function App() {
  return (
    <BrowserRouter>
      <PocketBuddyProvider>
        <AppShell />
      </PocketBuddyProvider>
    </BrowserRouter>
  )
}

export default App
