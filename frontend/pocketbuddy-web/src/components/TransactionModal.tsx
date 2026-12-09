import { useEffect, useMemo, useState } from 'react'
import { Trash2, X } from 'lucide-react'
import {
  convertMinorAmount,
  formatMinorForInput,
  getCurrencySpec,
  parseMajorInputToMinor,
} from '../domain/currency'
import { localizedCategoryName, localizedWalletName } from '../domain/seed'
import type { QuickAddParseResult, Transaction, TransactionType } from '../domain/types'
import { usePocketBuddy } from '../state/PocketBuddyProvider'
import { CategoryIcon } from './CategoryIcon'

function toDateTimeLocalValue(millis: number): string {
  const d = new Date(millis)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`
}

export function TransactionModal({
  open,
  editing,
  prefillQuickAdd,
  prefillDateIso,
  onClose,
}: {
  open: boolean
  editing: Transaction | null
  prefillQuickAdd: QuickAddParseResult | null
  prefillDateIso?: string | null
  onClose: () => void
}) {
  const {
    language,
    tr,
    accounts,
    categories,
    exchangeRatesToVnd,
    saveTransaction,
    deleteTransaction,
  } = usePocketBuddy()

  const [type, setType] = useState<TransactionType>('EXPENSE')
  const [accountId, setAccountId] = useState<string>('')
  const [toAccountId, setToAccountId] = useState<string>('')
  const [amountText, setAmountText] = useState('')
  const [toAmountText, setToAmountText] = useState('')
  const [categoryId, setCategoryId] = useState<string>('')
  const [note, setNote] = useState('')
  const [dateTimeLocal, setDateTimeLocal] = useState(() => toDateTimeLocalValue(Date.now()))
  const [confirmDelete, setConfirmDelete] = useState(false)

  useEffect(() => {
    if (!open) return
    setConfirmDelete(false)
    if (editing) {
      setType(editing.type)
      setAccountId(editing.accountId)
      setToAccountId(editing.toAccountId ?? accounts.find((a) => a.id !== editing.accountId)?.id ?? '')
      setAmountText(formatMinorForInput(editing.amount, editing.currencyCode))
      const toAcc = accounts.find((a) => a.id === editing.toAccountId)
      setToAmountText(
        editing.toAmount && toAcc ? formatMinorForInput(editing.toAmount, toAcc.currencyCode) : ''
      )
      setCategoryId(editing.categoryId ?? '')
      setNote(editing.note ?? '')
      setDateTimeLocal(toDateTimeLocalValue(editing.transactionTimeMillis))
      return
    }
    if (prefillQuickAdd) {
      const targetAcc = prefillQuickAdd.suggestedAccount ?? accounts[0]
      const targetToAcc =
        prefillQuickAdd.suggestedToAccount ?? accounts.find((a) => a.id !== targetAcc?.id)
      setType(prefillQuickAdd.type)
      setAccountId(targetAcc?.id ?? '')
      setToAccountId(targetToAcc?.id ?? '')
      const convertedAmt =
        prefillQuickAdd.amount && targetAcc
          ? convertMinorAmount(
              prefillQuickAdd.amount,
              prefillQuickAdd.currencyCode,
              targetAcc.currencyCode,
              exchangeRatesToVnd
            )
          : 0
      setAmountText(targetAcc && convertedAmt > 0 ? formatMinorForInput(convertedAmt, targetAcc.currencyCode) : '')
      setToAmountText('')
      setCategoryId(prefillQuickAdd.suggestedCategory?.id ?? '')
      setNote(prefillQuickAdd.note)
      setDateTimeLocal(toDateTimeLocalValue(prefillQuickAdd.transactionTimeMillis))
      return
    }
    const defaultAcc = accounts[0]
    setType('EXPENSE')
    setAccountId(defaultAcc?.id ?? '')
    setToAccountId(accounts[1]?.id ?? '')
    setAmountText('')
    setToAmountText('')
    const defaultCat = categories.find((c) => c.type === 'EXPENSE')
    setCategoryId(defaultCat?.id ?? '')
    setNote('')
    if (prefillDateIso) {
      setDateTimeLocal(`${prefillDateIso}T12:00`)
    } else {
      setDateTimeLocal(toDateTimeLocalValue(Date.now()))
    }
  }, [open, editing, prefillQuickAdd, prefillDateIso, accounts, categories, exchangeRatesToVnd])

  const selectedAccount = accounts.find((a) => a.id === accountId) ?? accounts[0]
  const selectedToAccount = accounts.find((a) => a.id === toAccountId)
  const isCrossCurrencyTransfer =
    type === 'TRANSFER' &&
    selectedAccount &&
    selectedToAccount &&
    selectedAccount.currencyCode !== selectedToAccount.currencyCode

  const filteredCategories = useMemo(
    () => categories.filter((c) => c.type === (type === 'INCOME' ? 'INCOME' : 'EXPENSE')),
    [categories, type]
  )

  useEffect(() => {
    if (type !== 'TRANSFER' && filteredCategories.length > 0) {
      if (!filteredCategories.some((c) => c.id === categoryId)) {
        setCategoryId(filteredCategories[0].id)
      }
    }
  }, [type, filteredCategories, categoryId])

  if (!open) return null

  const currencyCode = selectedAccount?.currencyCode ?? 'VND'
  const currencySpec = getCurrencySpec(currencyCode)
  const parsedAmountMinor = parseMajorInputToMinor(amountText, currencyCode)
  const autoConvertedToMinor =
    isCrossCurrencyTransfer && selectedToAccount
      ? convertMinorAmount(parsedAmountMinor, currencyCode, selectedToAccount.currencyCode, exchangeRatesToVnd)
      : parsedAmountMinor

  const canSave =
    parsedAmountMinor > 0 &&
    Boolean(selectedAccount) &&
    (type !== 'TRANSFER' || (Boolean(selectedToAccount) && selectedToAccount?.id !== selectedAccount?.id))

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    if (!canSave || !selectedAccount) return
    const parsedTime = Date.parse(dateTimeLocal) || Date.now()
    const customToMinor =
      isCrossCurrencyTransfer && selectedToAccount && toAmountText.trim()
        ? parseMajorInputToMinor(toAmountText, selectedToAccount.currencyCode)
        : autoConvertedToMinor

    saveTransaction({
      id: editing?.id,
      type,
      amount: parsedAmountMinor,
      currencyCode: selectedAccount.currencyCode,
      accountId: selectedAccount.id,
      toAccountId: type === 'TRANSFER' ? selectedToAccount?.id ?? null : null,
      toAmount: isCrossCurrencyTransfer ? customToMinor : null,
      categoryId: type === 'TRANSFER' ? null : categoryId || null,
      note,
      transactionTimeMillis: parsedTime,
      source: editing?.source ?? prefillQuickAdd?.source ?? 'MANUAL',
    })
    onClose()
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-[#0B1F17]/55 backdrop-blur-[2px] p-0 sm:p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="tx-modal-title"
    >
      <div className="pb-enter w-full sm:max-w-lg max-h-[92dvh] flex flex-col bg-[var(--bg-surface)] rounded-t-3xl sm:rounded-2xl overflow-hidden border border-[var(--border-hairline)]">
        {/* Header */}
        <div className="flex items-center justify-between px-5 py-4 border-b border-[var(--border-hairline)]">
          <h2 id="tx-modal-title" className="pb-heading text-[var(--ink-primary)]">
            {editing
              ? tr('Sửa giao dịch', 'Edit transaction')
              : tr('Ghi giao dịch mới', 'New transaction')}
          </h2>
          <div className="flex items-center gap-1">
            {editing && (
              <button
                type="button"
                onClick={() => setConfirmDelete(true)}
                className="pb-interactive p-2 rounded-xl text-[var(--expense)] hover:bg-red-50"
                aria-label={tr('Xóa giao dịch', 'Delete transaction')}
              >
                <Trash2 size={19} />
              </button>
            )}
            <button
              type="button"
              onClick={onClose}
              className="pb-interactive p-2 rounded-xl text-[var(--ink-muted)] hover:bg-[var(--bg-subtle)]"
              aria-label={tr('Đóng', 'Close')}
            >
              <X size={20} />
            </button>
          </div>
        </div>

        <form onSubmit={handleSubmit} className="flex-1 overflow-y-auto px-5 py-4 space-y-4">
          {confirmDelete && editing && (
            <div className="p-3.5 rounded-xl bg-red-50 border border-red-200 flex items-center justify-between gap-3">
              <p className="pb-sm text-red-900 font-medium">
                {tr('Xóa vĩnh viễn giao dịch này?', 'Delete this transaction?')}
              </p>
              <div className="flex items-center gap-2 shrink-0">
                <button
                  type="button"
                  onClick={() => setConfirmDelete(false)}
                  className="pb-interactive pb-sm px-3 py-1.5 rounded-lg bg-white text-[var(--ink-primary)] border border-[var(--border-hairline)]"
                >
                  {tr('Hủy', 'Cancel')}
                </button>
                <button
                  type="button"
                  onClick={() => {
                    deleteTransaction(editing.id)
                    onClose()
                  }}
                  className="pb-interactive pb-sm px-3 py-1.5 rounded-lg bg-[var(--expense)] text-white font-semibold"
                >
                  {tr('Xóa', 'Delete')}
                </button>
              </div>
            </div>
          )}

          {/* Connected Segmented Type Switcher */}
          <div
            role="tablist"
            className="grid grid-cols-3 p-1 rounded-xl bg-[var(--bg-subtle)] border border-[var(--border-hairline)]"
          >
            {(
              [
                { key: 'EXPENSE', label: tr('Chi tiêu', 'Expense') },
                { key: 'INCOME', label: tr('Thu nhập', 'Income') },
                { key: 'TRANSFER', label: tr('Chuyển ví', 'Transfer') },
              ] as const
            ).map((tab) => {
              const active = type === tab.key
              return (
                <button
                  key={tab.key}
                  type="button"
                  role="tab"
                  aria-selected={active}
                  onClick={() => setType(tab.key)}
                  className={`pb-interactive py-2 rounded-lg pb-sm font-semibold ${
                    active
                      ? 'bg-[var(--bg-surface)] text-[var(--forest-deep)] shadow-xs'
                      : 'text-[var(--ink-muted)] hover:text-[var(--ink-primary)]'
                  }`}
                >
                  {tab.label}
                </button>
              )
            })}
          </div>

          {/* Amount Input */}
          <div>
            <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1.5">
              {tr('Số tiền', 'Amount')} ({currencySpec.code})
            </label>
            <div className="relative">
              <input
                type="text"
                inputMode="decimal"
                value={amountText}
                onChange={(e) => setAmountText(e.target.value)}
                placeholder={currencySpec.minorFactor === 1 ? '55000' : '12.99'}
                className="tnum w-full px-4 py-3 pr-16 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] text-2xl font-bold text-[var(--ink-primary)] focus:outline-none focus:border-[var(--accent)]"
                required
              />
              <span className="absolute right-4 top-1/2 -translate-y-1/2 pb-body font-bold text-[var(--ink-muted)]">
                {currencySpec.symbol}
              </span>
            </div>
          </div>

          {/* Wallet Selection */}
          <div className={`grid gap-3 ${type === 'TRANSFER' ? 'grid-cols-1 sm:grid-cols-2' : 'grid-cols-1'}`}>
            <div>
              <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1.5">
                {type === 'TRANSFER' ? tr('Từ ví', 'From wallet') : tr('Ví thanh toán', 'Wallet')}
              </label>
              <select
                value={accountId}
                onChange={(e) => setAccountId(e.target.value)}
                className="w-full px-3.5 py-2.5 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body text-[var(--ink-primary)] focus:outline-none focus:border-[var(--accent)]"
              >
                {accounts.map((acc) => (
                  <option key={acc.id} value={acc.id}>
                    {localizedWalletName(acc.name, language)} ({acc.currencyCode})
                  </option>
                ))}
              </select>
            </div>

            {type === 'TRANSFER' && (
              <div>
                <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1.5">
                  {tr('Đến ví', 'To wallet')}
                </label>
                <select
                  value={toAccountId}
                  onChange={(e) => setToAccountId(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body text-[var(--ink-primary)] focus:outline-none focus:border-[var(--accent)]"
                >
                  {accounts
                    .filter((a) => a.id !== accountId)
                    .map((acc) => (
                      <option key={acc.id} value={acc.id}>
                        {localizedWalletName(acc.name, language)} ({acc.currencyCode})
                      </option>
                    ))}
                </select>
              </div>
            )}
          </div>

          {isCrossCurrencyTransfer && selectedToAccount && (
            <div>
              <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1.5">
                {tr(
                  `Số tiền nhận tại ${localizedWalletName(selectedToAccount.name, language)} (${selectedToAccount.currencyCode})`,
                  `Amount credited in ${selectedToAccount.currencyCode}`
                )}
              </label>
              <input
                type="text"
                inputMode="decimal"
                value={toAmountText}
                onChange={(e) => setToAmountText(e.target.value)}
                placeholder={formatMinorForInput(autoConvertedToMinor, selectedToAccount.currencyCode)}
                className="tnum w-full px-3.5 py-2.5 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body text-[var(--ink-primary)] focus:outline-none focus:border-[var(--accent)]"
              />
            </div>
          )}

          {/* Category Picker */}
          {type !== 'TRANSFER' && (
            <div>
              <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-2">
                {tr('Danh mục', 'Category')}
              </label>
              <div className="grid grid-cols-2 sm:grid-cols-3 gap-2">
                {filteredCategories.map((cat) => {
                  const selected = cat.id === categoryId
                  return (
                    <button
                      key={cat.id}
                      type="button"
                      onClick={() => setCategoryId(cat.id)}
                      className={`pb-interactive flex items-center gap-2.5 p-2 rounded-xl border text-left ${
                        selected
                          ? 'border-[var(--accent)] bg-[var(--accent-soft)]/75 text-[var(--forest-deep)] font-semibold'
                          : 'border-[var(--border-hairline)] bg-[var(--bg-surface)] text-[var(--ink-primary)] hover:bg-[var(--bg-subtle)]'
                      }`}
                    >
                      <CategoryIcon iconKey={cat.iconKey} colorHex={cat.colorHex} size={30} />
                      <span className="pb-sm truncate">{localizedCategoryName(cat.name, language)}</span>
                    </button>
                  )
                })}
              </div>
            </div>
          )}

          {/* Note + Date */}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1.5">
                {tr('Ghi chú', 'Note')}
              </label>
              <input
                type="text"
                value={note}
                onChange={(e) => setNote(e.target.value)}
                placeholder={tr('VD: Phở bò, Tiền nhà...', 'e.g. Lunch, Rent...')}
                className="w-full px-3.5 py-2.5 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body text-[var(--ink-primary)] focus:outline-none focus:border-[var(--accent)]"
              />
            </div>

            <div>
              <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1.5">
                {tr('Ngày & giờ', 'Date & time')}
              </label>
              <input
                type="datetime-local"
                value={dateTimeLocal}
                onChange={(e) => setDateTimeLocal(e.target.value)}
                className="tnum w-full px-3.5 py-2.5 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body text-[var(--ink-primary)] focus:outline-none focus:border-[var(--accent)]"
              />
            </div>
          </div>

          <div className="pt-2 pb-safe-bottom flex items-center gap-2.5">
            <button
              type="button"
              onClick={onClose}
              className="pb-interactive px-4 py-3 rounded-xl border border-[var(--border-hairline)] pb-body font-semibold text-[var(--ink-muted)] hover:bg-[var(--bg-subtle)]"
            >
              {tr('Hủy', 'Cancel')}
            </button>
            <button
              type="submit"
              disabled={!canSave}
              className="pb-interactive flex-1 py-3 rounded-xl bg-[var(--forest-deep)] text-white pb-body font-semibold hover:bg-[var(--forest-mid)] disabled:opacity-45"
            >
              {editing ? tr('Lưu thay đổi', 'Save changes') : tr('Lưu giao dịch', 'Save transaction')}
            </button>
          </div>
        </form>
      </div>
    </div>
  )
}
