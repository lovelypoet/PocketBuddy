import { useMemo, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { Camera, FileText, Plus, Search, X } from 'lucide-react'
import { TransactionRow } from '../components/TransactionRow'
import {
  convertMinorAmount,
  formatMoney,
  formatShortDate,
  localDateKey,
  normalizeVietnamese,
} from '../domain/currency'
import { localizedCategoryName, localizedWalletName } from '../domain/seed'
import type { Transaction, TransactionType } from '../domain/types'
import { usePocketBuddy } from '../state/PocketBuddyProvider'

export function ActivityPage({
  onOpenNewTx,
  onEditTx,
  onOpenNoteImport,
  onOpenReceiptScan,
}: {
  onOpenNewTx: () => void
  onEditTx: (tx: Transaction) => void
  onOpenNoteImport: () => void
  onOpenReceiptScan: () => void
}) {
  const [searchParams, setSearchParams] = useSearchParams()
  const categoryFilterParam = searchParams.get('category')

  const {
    language,
    tr,
    baseCurrency,
    exchangeRatesToVnd,
    accounts,
    categories,
    transactions,
  } = usePocketBuddy()

  const [query, setQuery] = useState('')
  const [typeFilter, setTypeFilter] = useState<'ALL' | TransactionType>('ALL')
  const [walletFilter, setWalletFilter] = useState<string>('ALL')

  const categoryMap = useMemo(() => new Map(categories.map((c) => [c.id, c])), [categories])
  const accountMap = useMemo(() => new Map(accounts.map((a) => [a.id, a])), [accounts])
  const activeCategory = categoryFilterParam ? categoryMap.get(categoryFilterParam) ?? null : null

  const filtered = useMemo(() => {
    const normQ = normalizeVietnamese(query)
    return transactions.filter((tx) => {
      if (typeFilter !== 'ALL' && tx.type !== typeFilter) return false
      if (walletFilter !== 'ALL' && tx.accountId !== walletFilter && tx.toAccountId !== walletFilter) {
        return false
      }
      if (categoryFilterParam && tx.categoryId !== categoryFilterParam) return false
      if (normQ) {
        const cat = tx.categoryId ? categoryMap.get(tx.categoryId) : null
        const acc = accountMap.get(tx.accountId)
        const haystack = normalizeVietnamese(
          [
            tx.note ?? '',
            tx.merchantName ?? '',
            cat?.name ?? '',
            cat ? localizedCategoryName(cat.name, language) : '',
            acc?.name ?? '',
          ].join(' ')
        )
        if (!haystack.includes(normQ)) return false
      }
      return true
    })
  }, [transactions, typeFilter, walletFilter, categoryFilterParam, query, categoryMap, accountMap, language])

  const grouped = useMemo(() => {
    const groups = new Map<string, { label: string; netBase: number; items: Transaction[] }>()
    for (const tx of filtered) {
      const key = localDateKey(tx.transactionTimeMillis)
      let g = groups.get(key)
      if (!g) {
        g = { label: formatShortDate(tx.transactionTimeMillis, language), netBase: 0, items: [] }
        groups.set(key, g)
      }
      g.items.push(tx)
      const converted = convertMinorAmount(tx.amount, tx.currencyCode, baseCurrency, exchangeRatesToVnd)
      if (tx.type === 'INCOME') g.netBase += converted
      else if (tx.type === 'EXPENSE') g.netBase -= converted
    }
    return Array.from(groups.entries())
  }, [filtered, language, baseCurrency, exchangeRatesToVnd])

  return (
    <div className="max-w-5xl mx-auto px-4 lg:px-8 pb-page-top pb-28 lg:pb-12 space-y-5">
      {/* Header + Bulk Import */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="pb-heading text-[var(--ink-primary)]">
          {tr('Lịch sử giao dịch', 'Activity')}
        </h1>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={onOpenReceiptScan}
            className="pb-interactive inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-[var(--border-hairline)] bg-[var(--bg-surface)] text-[var(--forest-deep)] pb-sm font-semibold hover:bg-[var(--bg-subtle)]"
          >
            <Camera size={16} />
            {tr('Quét bill', 'Scan')}
          </button>
          <button
            type="button"
            onClick={onOpenNoteImport}
            className="pb-interactive inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-[var(--accent-soft)] text-[var(--forest-deep)] pb-sm font-semibold hover:bg-[#d3ecdf]"
          >
            <FileText size={16} />
            {tr('Ghi chú', 'Notes')}
          </button>
          <button
            type="button"
            onClick={onOpenNewTx}
            className="pb-interactive inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-[var(--forest-deep)] text-white pb-sm font-semibold hover:bg-[var(--forest-mid)]"
          >
            <Plus size={16} />
            {tr('Thêm mới', 'Add')}
          </button>
        </div>
      </div>

      {/* Search + Non-button Segmented & Select Filters */}
      <div className="space-y-3">
        <div className="relative">
          <Search
            size={18}
            className="absolute left-3.5 top-1/2 -translate-y-1/2 text-[var(--ink-muted)] pointer-events-none"
          />
          <input
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder={tr('Tìm ghi chú, danh mục, ví...', 'Search notes, categories, wallets...')}
            className="w-full pl-10 pr-10 py-2.5 rounded-xl bg-[var(--bg-surface)] border border-[var(--border-hairline)] pb-body text-[var(--ink-primary)] focus:outline-none focus:border-[var(--accent)]"
          />
          {query && (
            <button
              type="button"
              onClick={() => setQuery('')}
              className="absolute right-2.5 top-1/2 -translate-y-1/2 p-1 text-[var(--ink-muted)]"
              aria-label={tr('Xóa tìm kiếm', 'Clear search')}
            >
              <X size={17} />
            </button>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-3">
          <div
            role="tablist"
            className="inline-flex p-1 rounded-xl bg-[var(--bg-subtle)] border border-[var(--border-hairline)]"
          >
            {(
              [
                { key: 'ALL', label: tr('Tất cả', 'All') },
                { key: 'EXPENSE', label: tr('Chi', 'Expense') },
                { key: 'INCOME', label: tr('Thu', 'Income') },
                { key: 'TRANSFER', label: tr('Chuyển', 'Transfer') },
              ] as const
            ).map((tab) => (
              <button
                key={tab.key}
                type="button"
                role="tab"
                aria-selected={typeFilter === tab.key}
                onClick={() => setTypeFilter(tab.key)}
                className={`pb-interactive px-3 py-1.5 rounded-lg pb-sm font-semibold ${
                  typeFilter === tab.key
                    ? 'bg-[var(--bg-surface)] text-[var(--forest-deep)] shadow-xs'
                    : 'text-[var(--ink-muted)] hover:text-[var(--ink-primary)]'
                }`}
              >
                {tab.label}
              </button>
            ))}
          </div>

          {accounts.length > 1 && (
            <select
              value={walletFilter}
              onChange={(e) => setWalletFilter(e.target.value)}
              aria-label={tr('Lọc theo ví', 'Filter by wallet')}
              className="px-3 py-2 rounded-xl bg-[var(--bg-surface)] border border-[var(--border-hairline)] pb-sm font-semibold text-[var(--ink-primary)] focus:outline-none focus:border-[var(--accent)]"
            >
              <option value="ALL">{tr('Tất cả các ví', 'All wallets')}</option>
              {accounts.map((acc) => (
                <option key={acc.id} value={acc.id}>
                  {localizedWalletName(acc.name, language)} ({acc.currencyCode})
                </option>
              ))}
            </select>
          )}

          {activeCategory && (
            <button
              type="button"
              onClick={() => {
                searchParams.delete('category')
                setSearchParams(searchParams)
              }}
              className="pb-interactive inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-[var(--forest-deep)] text-white pb-sm font-semibold"
            >
              {localizedCategoryName(activeCategory.name, language)}
              <X size={14} />
            </button>
          )}
        </div>
      </div>

      {/* Day-Grouped Flat Ledger */}
      {grouped.length === 0 ? (
        <div className="bg-[var(--bg-surface)] rounded-2xl border border-[var(--border-hairline)] p-10 text-center">
          <p className="pb-body font-semibold text-[var(--ink-primary)]">
            {tr('Chưa có giao dịch phù hợp', 'No matching transactions')}
          </p>
          <p className="pb-sm text-[var(--ink-muted)] mt-1">
            {tr('Thử đổi bộ lọc hoặc nhập giao dịch mới từ ghi chú.', 'Try clearing filters or importing from your notes.')}
          </p>
        </div>
      ) : (
        <div className="space-y-5">
          {grouped.map(([dayKey, group]) => (
            <section key={dayKey}>
              <div className="flex items-baseline justify-between px-1 mb-1.5">
                <h2 className="pb-sm font-bold text-[var(--ink-muted)]">{group.label}</h2>
                <span className="tnum pb-sm font-semibold text-[var(--ink-muted)]">
                  {formatMoney(group.netBase, baseCurrency, true)}
                </span>
              </div>
              <div className="bg-[var(--bg-surface)] rounded-2xl border border-[var(--border-hairline)] divide-y divide-[var(--border-hairline)] overflow-hidden">
                {group.items.map((tx) => (
                  <TransactionRow
                    key={tx.id}
                    transaction={tx}
                    category={tx.categoryId ? categoryMap.get(tx.categoryId) ?? null : null}
                    account={accountMap.get(tx.accountId) ?? null}
                    toAccount={tx.toAccountId ? accountMap.get(tx.toAccountId) ?? null : null}
                    language={language}
                    onClick={() => onEditTx(tx)}
                  />
                ))}
              </div>
            </section>
          ))}
        </div>
      )}
    </div>
  )
}
