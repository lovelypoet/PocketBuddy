import { useMemo, useState } from 'react'
import { Archive, Pencil, Plus, Scale, X } from 'lucide-react'
import { CategoryIcon } from '../components/CategoryIcon'
import {
  argbLongToCssHex,
  convertMinorAmount,
  formatMinorForInput,
  formatMoney,
  parseMajorInputToMinor,
  SUPPORTED_CURRENCIES,
} from '../domain/currency'
import { localizedWalletName, SELECTABLE_WALLET_COLORS } from '../domain/seed'
import type { AccountType, AccountWithBalance } from '../domain/types'
import { usePocketBuddy } from '../state/PocketBuddyProvider'

type BalanceUpdateStrategy = 'INITIAL_BALANCE' | 'ADJUSTMENT'

export function WalletsPage() {
  const {
    language,
    tr,
    baseCurrency,
    exchangeRatesToVnd,
    accountsWithBalances,
    saveAccount,
    archiveAccount,
    reconcileAccount,
  } = usePocketBuddy()

  const [editModal, setEditModal] = useState<{ open: boolean; editing: AccountWithBalance | null }>({
    open: false,
    editing: null,
  })
  const [name, setName] = useState('')
  const [type, setType] = useState<AccountType>('BANK')
  const [currencyCode, setCurrencyCode] = useState(baseCurrency)
  const [balanceText, setBalanceText] = useState('')
  const [editBalanceStrategy, setEditBalanceStrategy] = useState<BalanceUpdateStrategy>('INITIAL_BALANCE')
  const [colorHex, setColorHex] = useState(SELECTABLE_WALLET_COLORS[0])

  const [reconcileTarget, setReconcileTarget] = useState<AccountWithBalance | null>(null)
  const [targetBalanceText, setTargetBalanceText] = useState('')
  const [reconcileMode, setReconcileMode] = useState<BalanceUpdateStrategy>('INITIAL_BALANCE')

  const totalNetWorth = useMemo(
    () =>
      accountsWithBalances.reduce(
        (sum, item) =>
          sum + convertMinorAmount(item.currentBalance, item.account.currencyCode, baseCurrency, exchangeRatesToVnd),
        0
      ),
    [accountsWithBalances, baseCurrency, exchangeRatesToVnd]
  )

  const openEditor = (existing: AccountWithBalance | null) => {
    setEditModal({ open: true, editing: existing })
    setEditBalanceStrategy('INITIAL_BALANCE')
    if (existing) {
      setName(existing.account.name)
      setType(existing.account.type)
      setCurrencyCode(existing.account.currencyCode)
      setBalanceText(formatMinorForInput(existing.currentBalance, existing.account.currencyCode))
      setColorHex(existing.account.colorHex)
    } else {
      setName('')
      setType('BANK')
      setCurrencyCode(baseCurrency)
      setBalanceText('')
      setColorHex(SELECTABLE_WALLET_COLORS[accountsWithBalances.length % SELECTABLE_WALLET_COLORS.length])
    }
  }

  const editingTargetMinor = parseMajorInputToMinor(balanceText, currencyCode)
  const editingDelta = editModal.editing ? editingTargetMinor - editModal.editing.currentBalance : 0

  const handleSaveWallet = (e: React.FormEvent) => {
    e.preventDefault()
    if (!name.trim()) return

    if (!editModal.editing) {
      saveAccount({
        name,
        type,
        currencyCode,
        initialBalance: editingTargetMinor,
        colorHex,
      })
      setEditModal({ open: false, editing: null })
      return
    }

    const existingAcc = editModal.editing.account
    const delta = editingTargetMinor - editModal.editing.currentBalance

    if (delta === 0) {
      saveAccount({
        id: existingAcc.id,
        name,
        type,
        currencyCode,
        initialBalance: existingAcc.initialBalance,
        colorHex,
      })
    } else if (editBalanceStrategy === 'INITIAL_BALANCE') {
      // Shift opening balance silently so currentBalance matches the recounted balance exactly
      // without re-subtracting past expenses or adding fake income/expense transactions.
      saveAccount({
        id: existingAcc.id,
        name,
        type,
        currencyCode,
        initialBalance: existingAcc.initialBalance + delta,
        colorHex,
      })
    } else {
      saveAccount({
        id: existingAcc.id,
        name,
        type,
        currencyCode,
        initialBalance: existingAcc.initialBalance,
        colorHex,
      })
      reconcileAccount(existingAcc.id, editingTargetMinor, 'ADJUSTMENT')
    }

    setEditModal({ open: false, editing: null })
  }

  const reconcileTargetMinor = reconcileTarget
    ? parseMajorInputToMinor(targetBalanceText, reconcileTarget.account.currencyCode)
    : 0
  const reconcileDelta = reconcileTarget ? reconcileTargetMinor - reconcileTarget.currentBalance : 0

  const handleReconcile = (e: React.FormEvent) => {
    e.preventDefault()
    if (!reconcileTarget) return
    reconcileAccount(reconcileTarget.account.id, reconcileTargetMinor, reconcileMode)
    setReconcileTarget(null)
  }

  const walletTypeLabel = (t: AccountType) => {
    switch (t) {
      case 'CASH':
        return tr('Tiền mặt', 'Cash')
      case 'BANK':
        return tr('Ngân hàng', 'Bank')
      case 'E_WALLET':
        return tr('Ví điện tử', 'E-Wallet')
      case 'CREDIT_CARD':
        return tr('Thẻ tín dụng', 'Credit card')
    }
  }

  return (
    <div className="max-w-5xl mx-auto px-4 lg:px-8 pb-page-top pb-28 lg:pb-12 space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="pb-heading text-[var(--ink-primary)]">
          {tr('Ví & Tài khoản', 'Wallets & Accounts')}
        </h1>

        <button
          type="button"
          onClick={() => openEditor(null)}
          className="pb-interactive inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-[var(--forest-deep)] text-white pb-sm font-semibold hover:bg-[var(--forest-mid)]"
        >
          <Plus size={16} />
          {tr('Thêm ví mới', 'Add wallet')}
        </button>
      </div>

      {/* Total Net Worth Forest Band */}
      <section className="rounded-2xl bg-[var(--forest-deep)] text-white p-6">
        <div className="pb-sm text-white/75">{tr('Tổng tài sản ròng', 'Total net balance')}</div>
        <div className="pb-display-amount mt-1">{formatMoney(totalNetWorth, baseCurrency)}</div>
        <div className="mt-2 pb-sm text-white/75">
          {tr(
            `${accountsWithBalances.length} ví đang hoạt động · Quy đổi theo ${baseCurrency}`,
            `${accountsWithBalances.length} active wallets · Converted to ${baseCurrency}`
          )}
        </div>
      </section>

      {/* Flat Hairline Wallets List */}
      <section className="bg-[var(--bg-surface)] rounded-2xl border border-[var(--border-hairline)] divide-y divide-[var(--border-hairline)] overflow-hidden">
        {accountsWithBalances.map((item) => {
          const { account, currentBalance } = item
          const isForeign = account.currencyCode !== baseCurrency
          const converted = isForeign
            ? convertMinorAmount(currentBalance, account.currencyCode, baseCurrency, exchangeRatesToVnd)
            : null
          return (
            <div key={account.id} className="p-4 flex items-center gap-3.5">
              <CategoryIcon iconKey={account.iconKey} colorHex={account.colorHex} size={42} />

              <div className="min-w-0 flex-1">
                <div className="pb-body font-bold text-[var(--ink-primary)] truncate">
                  {localizedWalletName(account.name, language)}
                </div>
                <div className="pb-sm text-[var(--ink-muted)]">
                  {walletTypeLabel(account.type)} · {account.currencyCode}
                </div>
              </div>

              <div className="text-right mr-1">
                <div className="tnum pb-body font-extrabold text-[var(--ink-primary)]">
                  {formatMoney(currentBalance, account.currencyCode)}
                </div>
                {converted !== null && (
                  <div className="tnum pb-sm text-[var(--ink-muted)]">
                    ≈ {formatMoney(converted, baseCurrency)}
                  </div>
                )}
              </div>

              <div className="flex items-center gap-1 shrink-0">
                <button
                  type="button"
                  onClick={() => {
                    setReconcileTarget(item)
                    setReconcileMode('INITIAL_BALANCE')
                    setTargetBalanceText(formatMinorForInput(currentBalance, account.currencyCode))
                  }}
                  className="pb-interactive p-2 rounded-lg text-[var(--ink-muted)] hover:bg-[var(--bg-subtle)] hover:text-[var(--forest-deep)]"
                  title={tr('Đối soát số dư', 'Reconcile balance')}
                  aria-label={tr('Đối soát số dư', 'Reconcile balance')}
                >
                  <Scale size={17} />
                </button>
                <button
                  type="button"
                  onClick={() => openEditor(item)}
                  className="pb-interactive p-2 rounded-lg text-[var(--ink-muted)] hover:bg-[var(--bg-subtle)] hover:text-[var(--forest-deep)]"
                  title={tr('Sửa ví & số dư hiện tại', 'Edit wallet & current balance')}
                  aria-label={tr('Sửa ví', 'Edit wallet')}
                >
                  <Pencil size={17} />
                </button>
                {accountsWithBalances.length > 1 && (
                  <button
                    type="button"
                    onClick={() => archiveAccount(account.id)}
                    className="pb-interactive p-2 rounded-lg text-[var(--ink-muted)] hover:bg-red-50 hover:text-[var(--expense)]"
                    title={tr('Lưu trữ ví', 'Archive wallet')}
                    aria-label={tr('Lưu trữ ví', 'Archive wallet')}
                  >
                    <Archive size={17} />
                  </button>
                )}
              </div>
            </div>
          )
        })}
      </section>

      {/* Add / Edit Wallet Modal */}
      {editModal.open && (
        <div
          className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-[#0B1F17]/55 backdrop-blur-[2px] p-0 sm:p-4"
          role="dialog"
          aria-modal="true"
        >
          <div className="pb-enter w-full sm:max-w-md max-h-[92dvh] flex flex-col bg-[var(--bg-surface)] rounded-t-3xl sm:rounded-2xl border border-[var(--border-hairline)] overflow-hidden">
            <div className="flex items-center justify-between px-5 py-4 border-b border-[var(--border-hairline)]">
              <h2 className="pb-heading text-[var(--ink-primary)]">
                {editModal.editing ? tr('Chỉnh sửa ví', 'Edit wallet') : tr('Thêm ví mới', 'New wallet')}
              </h2>
              <button
                type="button"
                onClick={() => setEditModal({ open: false, editing: null })}
                className="p-2 rounded-lg text-[var(--ink-muted)] hover:bg-[var(--bg-subtle)]"
              >
                <X size={20} />
              </button>
            </div>

            <form onSubmit={handleSaveWallet} className="flex-1 overflow-y-auto p-5 space-y-4">
              <div>
                <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1">
                  {tr('Tên ví', 'Wallet name')}
                </label>
                <input
                  type="text"
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  placeholder={tr('VD: BNP Paribas, MoMo, Tiền mặt...', 'e.g. BNP Paribas, Revolut, Cash...')}
                  required
                  className="w-full px-3.5 py-2.5 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body text-[var(--ink-primary)]"
                />
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1">
                    {tr('Loại ví', 'Wallet type')}
                  </label>
                  <select
                    value={type}
                    onChange={(e) => setType(e.target.value as AccountType)}
                    className="w-full px-3 py-2.5 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body text-[var(--ink-primary)]"
                  >
                    <option value="CASH">{tr('Tiền mặt', 'Cash')}</option>
                    <option value="BANK">{tr('Ngân hàng', 'Bank')}</option>
                    <option value="E_WALLET">{tr('Ví điện tử', 'E-Wallet')}</option>
                    <option value="CREDIT_CARD">{tr('Thẻ tín dụng', 'Credit card')}</option>
                  </select>
                </div>

                <div>
                  <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1">
                    {tr('Tiền tệ', 'Currency')}
                  </label>
                  <select
                    value={currencyCode}
                    onChange={(e) => setCurrencyCode(e.target.value)}
                    className="w-full px-3 py-2.5 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body text-[var(--ink-primary)]"
                  >
                    {SUPPORTED_CURRENCIES.map((c) => (
                      <option key={c.code} value={c.code}>
                        {c.code} ({c.symbol})
                      </option>
                    ))}
                  </select>
                </div>
              </div>

              <div>
                <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1">
                  {editModal.editing
                    ? `${tr('Số dư hiện tại', 'Current balance')} (${currencyCode})`
                    : `${tr('Số dư ban đầu', 'Opening balance')} (${currencyCode})`}
                </label>
                <input
                  type="text"
                  inputMode="decimal"
                  value={balanceText}
                  onChange={(e) => setBalanceText(e.target.value)}
                  placeholder="0"
                  className="tnum w-full px-3.5 py-2.5 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body font-bold text-[var(--ink-primary)]"
                />
                {editModal.editing && (
                  <p className="mt-1.5 text-xs text-[var(--ink-muted)]">
                    {tr(
                      'Nhập đúng số tiền thực tế bạn vừa đếm được — app sẽ cập nhật thẳng số dư này mà không trừ lại các khoản chi cũ.',
                      'Enter your actual counted balance — the wallet will update directly without re-subtracting past expenses.'
                    )}
                  </p>
                )}
              </div>

              {editModal.editing && editingDelta !== 0 && (
                <div className="p-3.5 rounded-xl bg-[var(--accent-soft)]/55 border border-[var(--forest-deep)]/20 space-y-2.5">
                  <div className="flex items-center justify-between text-xs font-bold text-[var(--forest-deep)]">
                    <span>{tr('Cập nhật số dư hiện tại', 'Updating current balance')}</span>
                    <span className="tnum">
                      {editingDelta > 0 ? '+' : ''}
                      {formatMoney(editingDelta, currencyCode)}
                    </span>
                  </div>
                  <div className="space-y-1.5">
                    <label className="flex items-start gap-2 text-xs text-[var(--ink-primary)] cursor-pointer">
                      <input
                        type="radio"
                        name="editBalanceStrategy"
                        checked={editBalanceStrategy === 'INITIAL_BALANCE'}
                        onChange={() => setEditBalanceStrategy('INITIAL_BALANCE')}
                        className="mt-0.5 accent-[var(--forest-deep)]"
                      />
                      <span>
                        <strong className="text-[var(--forest-deep)]">
                          {tr('Chốt thẳng mốc số dư (Khuyên dùng)', 'Update balance directly (Recommended)')}
                        </strong>
                        {' — '}
                        {tr('không tạo giao dịch giả, giữ nguyên báo cáo Thu/Chi.', 'no fake transaction, keeps reports clean.')}
                      </span>
                    </label>
                    <label className="flex items-start gap-2 text-xs text-[var(--ink-primary)] cursor-pointer">
                      <input
                        type="radio"
                        name="editBalanceStrategy"
                        checked={editBalanceStrategy === 'ADJUSTMENT'}
                        onChange={() => setEditBalanceStrategy('ADJUSTMENT')}
                        className="mt-0.5 accent-[var(--forest-deep)]"
                      />
                      <span>
                        {tr('Ghi nhận phần chênh lệch vào Thu/Chi tháng này', 'Record the difference in this month’s Income/Expense')}
                      </span>
                    </label>
                  </div>
                </div>
              )}

              <div>
                <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1.5">
                  {tr('Màu nhận diện', 'Accent color')}
                </label>
                <div className="flex items-center gap-2.5">
                  {SELECTABLE_WALLET_COLORS.map((hex) => (
                    <button
                      key={hex}
                      type="button"
                      onClick={() => setColorHex(hex)}
                      className={`w-7 h-7 rounded-full pb-interactive ${
                        colorHex === hex ? 'ring-2 ring-offset-2 ring-[var(--forest-deep)]' : ''
                      }`}
                      style={{ backgroundColor: argbLongToCssHex(hex) }}
                      aria-label={`Color ${hex.toString(16)}`}
                    />
                  ))}
                </div>
              </div>

              <div className="flex items-center gap-2.5 pt-2 pb-safe-bottom">
                <button
                  type="button"
                  onClick={() => setEditModal({ open: false, editing: null })}
                  className="px-4 py-2.5 rounded-xl border border-[var(--border-hairline)] pb-body font-semibold text-[var(--ink-muted)]"
                >
                  {tr('Hủy', 'Cancel')}
                </button>
                <button
                  type="submit"
                  className="pb-interactive flex-1 py-2.5 rounded-xl bg-[var(--forest-deep)] text-white pb-body font-semibold hover:bg-[var(--forest-mid)]"
                >
                  {tr('Lưu ví', 'Save wallet')}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Reconcile Modal */}
      {reconcileTarget && (
        <div
          className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-[#0B1F17]/55 backdrop-blur-[2px] p-0 sm:p-4"
          role="dialog"
          aria-modal="true"
        >
          <div className="pb-enter w-full sm:max-w-md bg-[var(--bg-surface)] rounded-t-3xl sm:rounded-2xl border border-[var(--border-hairline)] overflow-hidden">
            <div className="flex items-center justify-between px-5 py-4 border-b border-[var(--border-hairline)]">
              <h2 className="pb-heading text-[var(--ink-primary)]">
                {tr('Cập nhật & Đối soát số dư', 'Update & Reconcile balance')}
              </h2>
              <button
                type="button"
                onClick={() => setReconcileTarget(null)}
                className="p-2 rounded-lg text-[var(--ink-muted)] hover:bg-[var(--bg-subtle)]"
              >
                <X size={20} />
              </button>
            </div>
            <form onSubmit={handleReconcile} className="p-5 space-y-4">
              <div className="flex items-center justify-between px-3.5 py-2.5 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-sm">
                <span className="text-[var(--ink-muted)]">{tr('Số dư đang ghi trên sổ', 'Current recorded balance')}</span>
                <span className="tnum font-bold text-[var(--ink-primary)]">
                  {formatMoney(reconcileTarget.currentBalance, reconcileTarget.account.currencyCode)}
                </span>
              </div>
              <div>
                <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1">
                  {tr('Số dư thực tế hiện có', 'Actual current balance')} ({reconcileTarget.account.currencyCode})
                </label>
                <input
                  type="text"
                  inputMode="decimal"
                  value={targetBalanceText}
                  onChange={(e) => setTargetBalanceText(e.target.value)}
                  required
                  className="tnum w-full px-3.5 py-2.5 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body font-bold text-[var(--ink-primary)]"
                />
                {reconcileDelta !== 0 && (
                  <p className="mt-1.5 text-xs font-semibold text-[var(--forest-deep)] tnum">
                    {tr('Chênh lệch:', 'Difference:')} {reconcileDelta > 0 ? '+' : ''}
                    {formatMoney(reconcileDelta, reconcileTarget.account.currencyCode)}
                  </p>
                )}
              </div>

              <div className="space-y-2">
                <label className="flex items-start gap-2.5 pb-sm text-[var(--ink-primary)] cursor-pointer">
                  <input
                    type="radio"
                    name="reconcileMode"
                    checked={reconcileMode === 'INITIAL_BALANCE'}
                    onChange={() => setReconcileMode('INITIAL_BALANCE')}
                    className="mt-1 accent-[var(--forest-deep)]"
                  />
                  <span>
                    <strong className="text-[var(--forest-deep)]">
                      {tr('Cập nhật thẳng số dư hiện tại (Khuyên dùng)', 'Update current balance directly (Recommended)')}
                    </strong>
                    <span className="block text-xs text-[var(--ink-muted)]">
                      {tr(
                        'Đặt số dư về đúng con số vừa đếm, không tạo giao dịch giả và không làm lệch báo cáo Thu/Chi.',
                        'Sets exact balance immediately without adding fake income/expense transactions.'
                      )}
                    </span>
                  </span>
                </label>
                <label className="flex items-start gap-2.5 pb-sm text-[var(--ink-primary)] cursor-pointer">
                  <input
                    type="radio"
                    name="reconcileMode"
                    checked={reconcileMode === 'ADJUSTMENT'}
                    onChange={() => setReconcileMode('ADJUSTMENT')}
                    className="mt-1 accent-[var(--forest-deep)]"
                  />
                  <span>
                    {tr('Tạo giao dịch điều chỉnh chênh lệch', 'Create an adjustment transaction')}
                    <span className="block text-xs text-[var(--ink-muted)]">
                      {tr(
                        'Tính khoản thừa/thiếu vào báo cáo Thu/Chi tháng này.',
                        'Includes the surplus/shortfall in this month’s Income/Expense report.'
                      )}
                    </span>
                  </span>
                </label>
              </div>

              <div className="flex items-center gap-2.5 pt-2 pb-safe-bottom">
                <button
                  type="button"
                  onClick={() => setReconcileTarget(null)}
                  className="px-4 py-2.5 rounded-xl border border-[var(--border-hairline)] pb-body font-semibold text-[var(--ink-muted)]"
                >
                  {tr('Hủy', 'Cancel')}
                </button>
                <button
                  type="submit"
                  className="pb-interactive flex-1 py-2.5 rounded-xl bg-[var(--forest-deep)] text-white pb-body font-semibold hover:bg-[var(--forest-mid)]"
                >
                  {tr('Cập nhật số dư', 'Update balance')}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  )
}
