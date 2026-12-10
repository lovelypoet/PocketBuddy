import { useEffect, useMemo, useRef, useState } from 'react'
import { AlertTriangle, ClipboardPaste, FileUp, Plus, Trash2, X } from 'lucide-react'
import { formatMoney } from '../domain/currency'
import { localizedCategoryName, localizedWalletName } from '../domain/seed'
import type { TransactionType } from '../domain/types'
import { usePocketBuddy } from '../state/PocketBuddyProvider'

export function NoteImportModal({
  open,
  onClose,
}: {
  open: boolean
  onClose: () => void
}) {
  const {
    language,
    tr,
    accounts,
    categories,
    baseCurrency,
    parseNoteInput,
    createQuickCurrencyWallet,
    saveNoteImportBatch,
    showToast,
  } = usePocketBuddy()

  const fileInputRef = useRef<HTMLInputElement | null>(null)
  const [rawText, setRawText] = useState('')
  const [fileName, setFileName] = useState<string | null>(null)
  const [selectedAccountId, setSelectedAccountId] = useState<string>('')
  const [checkedIds, setCheckedIds] = useState<Record<number, boolean>>({})
  const [categoryOverrides, setCategoryOverrides] = useState<Record<number, string>>({})
  const [typeOverrides, setTypeOverrides] = useState<Record<number, TransactionType>>({})
  const [showSkipped, setShowSkipped] = useState(false)

  const parseResult = useMemo(() => parseNoteInput(rawText), [rawText, parseNoteInput])

  useEffect(() => {
    if (!open) return
    const matching = accounts.find(
      (a) => a.currencyCode.toUpperCase() === parseResult.dominantCurrency.toUpperCase()
    )
    const current = accounts.find((a) => a.id === selectedAccountId)
    if (!current || (matching && current.currencyCode.toUpperCase() !== parseResult.dominantCurrency.toUpperCase())) {
      setSelectedAccountId(matching?.id ?? accounts[0]?.id ?? '')
    }
  }, [open, accounts, parseResult.dominantCurrency, selectedAccountId])

  useEffect(() => {
    const nextChecked: Record<number, boolean> = {}
    parseResult.entries.forEach((e) => {
      nextChecked[e.id] = !e.isPossibleDuplicate
    })
    setCheckedIds(nextChecked)
    setCategoryOverrides({})
    setTypeOverrides({})
  }, [parseResult.entries])

  if (!open) return null

  const selectedEntries = parseResult.entries.filter((e) => checkedIds[e.id])
  const duplicateCount = parseResult.entries.filter((e) => e.isPossibleDuplicate).length
  const hasMatchingWallet = accounts.some(
    (a) => a.currencyCode.toUpperCase() === parseResult.dominantCurrency.toUpperCase()
  )
  const targetAccount = accounts.find((a) => a.id === selectedAccountId) ?? accounts[0]

  const totalsByCurrency = new Map<string, number>()
  selectedEntries.forEach((e) => {
    const t = typeOverrides[e.id] ?? e.type
    const delta = t === 'INCOME' ? e.amountMinor : -e.amountMinor
    totalsByCurrency.set(e.currencyCode, (totalsByCurrency.get(e.currencyCode) ?? 0) + delta)
  })

  const handleFileChange = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0]
    if (!file) return
    try {
      const content = await file.text()
      setRawText(content)
      setFileName(file.name)
    } catch {
      showToast(tr('Không đọc được file ghi chú.', 'Could not read note file.'), 'error')
    } finally {
      e.target.value = ''
    }
  }

  const handlePaste = async () => {
    try {
      const clip = await navigator.clipboard.readText()
      if (clip.trim()) {
        setRawText(clip)
        setFileName(null)
      } else {
        showToast(tr('Khay nhớ tạm đang trống.', 'Clipboard is empty.'))
      }
    } catch {
      showToast(
        tr('Hãy chạm giữ vào ô bên dưới rồi chọn Dán.', 'Long-press the text box below and tap Paste.')
      )
    }
  }

  const handleCommit = () => {
    if (!selectedEntries.length || !targetAccount) return
    saveNoteImportBatch(
      selectedEntries.map((entry) => {
        const type = typeOverrides[entry.id] ?? entry.type
        const catId = categoryOverrides[entry.id] ?? entry.suggestedCategory?.id ?? null
        return {
          type,
          amountMinor: entry.amountMinor,
          currencyCode: entry.currencyCode,
          accountId: targetAccount.id,
          categoryId: catId,
          note: entry.note,
          transactionTimeMillis: entry.transactionTimeMillis,
        }
      })
    )
    setRawText('')
    setFileName(null)
    onClose()
  }

  const allChecked = parseResult.entries.length > 0 && selectedEntries.length === parseResult.entries.length

  return (
    <div
      className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-[#0B1F17]/55 backdrop-blur-[2px] p-0 sm:p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="note-import-title"
    >
      <div className="pb-enter w-full sm:max-w-2xl max-h-[92dvh] flex flex-col bg-[var(--bg-surface)] rounded-t-3xl sm:rounded-2xl overflow-hidden border border-[var(--border-hairline)]">
        {/* Header */}
        <div className="flex items-center justify-between px-5 py-4 border-b border-[var(--border-hairline)]">
          <div>
            <h2 id="note-import-title" className="pb-heading text-[var(--ink-primary)]">
              {tr('Nhập từ ghi chú', 'Import from notes')}
            </h2>
            <p className="pb-sm text-[var(--ink-muted)]">
              {tr('Mở file .txt/.md hoặc dán trực tiếp từ Apple Notes, Keep', 'Open a .txt/.md file or paste from Apple Notes')}
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="pb-interactive p-2 rounded-xl text-[var(--ink-muted)] hover:bg-[var(--bg-subtle)]"
            aria-label={tr('Đóng', 'Close')}
          >
            <X size={20} />
          </button>
        </div>

        {/* Scrollable Content */}
        <div className="flex-1 overflow-y-auto px-5 py-4 space-y-4">
          <input
            ref={fileInputRef}
            type="file"
            accept=".txt,.md,.csv,text/plain,text/markdown,text/csv"
            onChange={handleFileChange}
            className="hidden"
          />

          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => fileInputRef.current?.click()}
              className="pb-interactive inline-flex items-center gap-2 px-3.5 py-2 rounded-xl border border-[var(--border-hairline)] bg-[var(--bg-canvas)] pb-sm font-semibold text-[var(--ink-primary)] hover:bg-[var(--bg-subtle)]"
            >
              <FileUp size={16} />
              {tr('Chọn file', 'Open file')}
            </button>
            <button
              type="button"
              onClick={handlePaste}
              className="pb-interactive inline-flex items-center gap-2 px-3.5 py-2 rounded-xl border border-[var(--border-hairline)] bg-[var(--bg-canvas)] pb-sm font-semibold text-[var(--ink-primary)] hover:bg-[var(--bg-subtle)]"
            >
              <ClipboardPaste size={16} />
              {tr('Dán nhanh', 'Paste')}
            </button>
            {rawText && (
              <button
                type="button"
                onClick={() => {
                  setRawText('')
                  setFileName(null)
                }}
                className="pb-interactive inline-flex items-center gap-1.5 px-3 py-2 rounded-xl pb-sm font-medium text-[var(--ink-muted)] hover:bg-[var(--bg-subtle)]"
              >
                <Trash2 size={15} />
                {tr('Xóa', 'Clear')}
              </button>
            )}
            {fileName && (
              <span className="pb-sm text-[var(--accent)] font-medium truncate">
                {fileName}
              </span>
            )}
          </div>

          <textarea
            value={rawText}
            onChange={(e) => setRawText(e.target.value)}
            rows={5}
            placeholder={tr(
              '29/10/2026\nTiền điện thoại: 12.99€\nTiền đi chợ: 13eu + 4.9eu\nĐi chợ tuần 4: 18.9( Hùng nợ 18.9)',
              '29/10/2026\nPhone bill: 12.99€\nGroceries: 13eu + 4.9eu\nCoffee 35k'
            )}
            className="w-full p-3.5 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body text-[var(--ink-primary)] placeholder:text-[var(--ink-muted)]/70 focus:outline-none focus:border-[var(--accent)] resize-y"
          />

          {/* Target Wallet & Quick Currency Creation */}
          {parseResult.entries.length > 0 && (
            <div className="space-y-3 pt-1">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <label className="pb-sm font-semibold text-[var(--ink-primary)]">
                  {tr('Ví lưu giao dịch', 'Save to wallet')}
                </label>
                <div className="flex items-center gap-2">
                  <select
                    value={selectedAccountId}
                    onChange={(e) => setSelectedAccountId(e.target.value)}
                    className="px-3 py-1.5 rounded-lg bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-sm font-semibold text-[var(--ink-primary)] focus:outline-none focus:border-[var(--accent)]"
                  >
                    {accounts.map((acc) => (
                      <option key={acc.id} value={acc.id}>
                        {localizedWalletName(acc.name, language)} ({acc.currencyCode})
                      </option>
                    ))}
                  </select>
                  {!hasMatchingWallet && (
                    <button
                      type="button"
                      onClick={() => {
                        const newId = createQuickCurrencyWallet(parseResult.dominantCurrency)
                        setSelectedAccountId(newId)
                      }}
                      className="pb-interactive inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-[var(--accent-soft)] text-[var(--forest-deep)] pb-sm font-semibold hover:bg-[#d3ecdf]"
                    >
                      <Plus size={15} />
                      {tr(`Ví ${parseResult.dominantCurrency}`, `${parseResult.dominantCurrency} wallet`)}
                    </button>
                  )}
                </div>
              </div>

              {!hasMatchingWallet && (
                <p className="pb-sm text-[var(--ink-muted)]">
                  {tr(
                    `Ghi chú dùng tiền ${parseResult.dominantCurrency}. Bạn có thể tạo nhanh Ví ${parseResult.dominantCurrency} hoặc để app tự quy đổi sang ${targetAccount?.currencyCode ?? baseCurrency}.`,
                    `Note is in ${parseResult.dominantCurrency}. Create a ${parseResult.dominantCurrency} wallet or auto-convert to ${targetAccount?.currencyCode ?? baseCurrency}.`
                  )}
                </p>
              )}

              {/* Summary Header */}
              <div className="flex flex-wrap items-center justify-between gap-2 pt-2 border-t border-[var(--border-hairline)]">
                <div>
                  <div className="pb-body font-bold text-[var(--ink-primary)]">
                    {tr(
                      `Tìm thấy ${parseResult.entries.length} giao dịch (${parseResult.detectedDateCount} ngày)`,
                      `Found ${parseResult.entries.length} items (${parseResult.detectedDateCount} dates)`
                    )}
                  </div>
                  <div className="tnum pb-sm text-[var(--ink-muted)]">
                    {tr(`Đã chọn ${selectedEntries.length}: `, `Selected ${selectedEntries.length}: `)}
                    {Array.from(totalsByCurrency.entries())
                      .map(([code, net]) => (net > 0 ? '+' : net < 0 ? '-' : '') + formatMoney(Math.abs(net), code))
                      .join(' · ') || '0'}
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => {
                    const next: Record<number, boolean> = {}
                    parseResult.entries.forEach((e) => {
                      next[e.id] = !allChecked
                    })
                    setCheckedIds(next)
                  }}
                  className="pb-interactive pb-sm font-semibold text-[var(--accent)] hover:underline"
                >
                  {allChecked ? tr('Bỏ chọn hết', 'Uncheck all') : tr('Chọn tất cả', 'Select all')}
                </button>
              </div>

              {duplicateCount > 0 && (
                <div className="flex items-start gap-2.5 p-3 rounded-xl bg-amber-50 border border-amber-200/80 text-amber-900 pb-sm">
                  <AlertTriangle size={17} className="shrink-0 mt-0.5 text-[var(--warning)]" />
                  <span>
                    {tr(
                      `Phát hiện ${duplicateCount} dòng có thể trùng và đã tạm bỏ chọn. Bạn có thể tick lại nếu muốn lưu.`,
                      `${duplicateCount} possible duplicate(s) auto-unchecked. Tick again if intentional.`
                    )}
                  </span>
                </div>
              )}

              {/* Flat Hairline Ledger Preview */}
              <div className="rounded-xl border border-[var(--border-hairline)] divide-y divide-[var(--border-hairline)] overflow-hidden">
                {parseResult.entries.map((entry) => {
                  const checked = Boolean(checkedIds[entry.id])
                  const activeType = typeOverrides[entry.id] ?? entry.type
                  const activeCatId = categoryOverrides[entry.id] ?? entry.suggestedCategory?.id ?? ''
                  const matchingCats = categories.filter(
                    (c) => c.type === (activeType === 'INCOME' ? 'INCOME' : 'EXPENSE')
                  )

                  return (
                    <div
                      key={entry.id}
                      className={`flex items-start gap-3 px-3.5 py-3 ${
                        checked ? 'bg-[var(--bg-surface)]' : 'bg-[var(--bg-canvas)]/70 opacity-75'
                      }`}
                    >
                      <input
                        type="checkbox"
                        checked={checked}
                        onChange={(e) => setCheckedIds((prev) => ({ ...prev, [entry.id]: e.target.checked }))}
                        className="mt-1 h-4 w-4 accent-[var(--forest-deep)] cursor-pointer shrink-0"
                        aria-label={entry.note}
                      />

                      <div className="min-w-0 flex-1 space-y-1.5">
                        <div className="flex items-baseline justify-between gap-3">
                          <span className="pb-body font-semibold text-[var(--ink-primary)] break-words">
                            {entry.note}
                          </span>
                          <span
                            className={`tnum pb-body font-bold shrink-0 ${
                              activeType === 'INCOME' ? 'text-[var(--income)]' : 'text-[var(--expense)]'
                            }`}
                          >
                            {activeType === 'INCOME' ? '+' : '-'}
                            {formatMoney(entry.amountMinor, entry.currencyCode)}
                          </span>
                        </div>

                        <div className="flex flex-wrap items-center gap-x-3 gap-y-1 pb-sm text-[var(--ink-muted)]">
                          <span className="tnum">{entry.dateDisplay}</span>
                          <button
                            type="button"
                            onClick={() => {
                              const nextType: TransactionType = activeType === 'INCOME' ? 'EXPENSE' : 'INCOME'
                              setTypeOverrides((prev) => ({ ...prev, [entry.id]: nextType }))
                              const fallbackCat = categories.find((c) => c.type === nextType)
                              if (fallbackCat) {
                                setCategoryOverrides((prev) => ({ ...prev, [entry.id]: fallbackCat.id }))
                              }
                            }}
                            className="font-semibold text-[var(--accent)] hover:underline"
                          >
                            {activeType === 'INCOME' ? tr('Thu nhập', 'Income') : tr('Chi tiêu', 'Expense')}
                          </button>

                          <select
                            value={activeCatId}
                            onChange={(e) =>
                              setCategoryOverrides((prev) => ({ ...prev, [entry.id]: e.target.value }))
                            }
                            aria-label={tr('Chọn danh mục', 'Select category')}
                            className="bg-transparent border-b border-[var(--border-hairline)] py-0.5 pb-sm text-[var(--ink-primary)] focus:outline-none focus:border-[var(--accent)]"
                          >
                            {matchingCats.map((cat) => (
                              <option key={cat.id} value={cat.id}>
                                {localizedCategoryName(cat.name, language)}
                              </option>
                            ))}
                          </select>

                          {entry.isPossibleDuplicate && (
                            <span className="font-semibold text-[var(--warning)]">
                              {tr('Có thể trùng', 'Possible duplicate')}
                            </span>
                          )}
                        </div>
                      </div>
                    </div>
                  )
                })}
              </div>

              {parseResult.skippedLines.length > 0 && (
                <div className="pt-1">
                  <button
                    type="button"
                    onClick={() => setShowSkipped((s) => !s)}
                    className="pb-sm text-[var(--ink-muted)] hover:text-[var(--ink-primary)] font-medium"
                  >
                    {tr(
                      `Đã bỏ qua ${parseResult.skippedLines.length} dòng không có số tiền`,
                      `Skipped ${parseResult.skippedLines.length} line(s) without an amount`
                    )}
                  </button>
                  {showSkipped && (
                    <ul className="mt-2 space-y-1 pl-4 list-disc pb-sm text-[var(--ink-muted)]">
                      {parseResult.skippedLines.map((s) => (
                        <li key={s.lineNumber}>
                          L{s.lineNumber}: {s.rawLine}
                        </li>
                      ))}
                    </ul>
                  )}
                </div>
              )}
            </div>
          )}
        </div>

        {/* Sticky Footer */}
        <div className="flex items-center gap-2.5 px-5 py-3.5 border-t border-[var(--border-hairline)] bg-[var(--bg-surface)] pb-safe-bottom">
          <button
            type="button"
            onClick={onClose}
            className="pb-interactive px-4 py-3 rounded-xl border border-[var(--border-hairline)] pb-body font-semibold text-[var(--ink-muted)] hover:bg-[var(--bg-subtle)]"
          >
            {tr('Hủy', 'Cancel')}
          </button>
          <button
            type="button"
            onClick={handleCommit}
            disabled={selectedEntries.length === 0 || !targetAccount}
            className="pb-interactive flex-1 py-3 rounded-xl bg-[var(--forest-deep)] text-white pb-body font-semibold hover:bg-[var(--forest-mid)] disabled:opacity-45"
          >
            {selectedEntries.length > 0
              ? tr(`Lưu ${selectedEntries.length} giao dịch`, `Save ${selectedEntries.length} transactions`)
              : tr('Dán hoặc mở file ghi chú', 'Paste or open a note')}
          </button>
        </div>
      </div>
    </div>
  )
}
