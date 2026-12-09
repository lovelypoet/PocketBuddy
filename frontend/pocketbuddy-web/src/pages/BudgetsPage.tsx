import { useMemo, useState } from 'react'
import { ChevronLeft, ChevronRight, Plus, Trash2, X } from 'lucide-react'
import { CategoryIcon } from '../components/CategoryIcon'
import {
  convertMinorAmount,
  formatMinorForInput,
  formatMoney,
  getCurrencySpec,
  parseMajorInputToMinor,
  yearMonthKey,
} from '../domain/currency'
import { localizedCategoryName } from '../domain/seed'
import { usePocketBuddy } from '../state/PocketBuddyProvider'

export function BudgetsPage() {
  const {
    language,
    tr,
    baseCurrency,
    exchangeRatesToVnd,
    categories,
    transactions,
    budgets,
    upsertBudget,
    deleteBudget,
  } = usePocketBuddy()

  const [monthCursor, setMonthCursor] = useState(() => {
    const n = new Date()
    return new Date(n.getFullYear(), n.getMonth(), 1)
  })
  const [modalOpen, setModalOpen] = useState(false)
  const [selectedCatId, setSelectedCatId] = useState('')
  const [limitText, setLimitText] = useState('')

  const ym = yearMonthKey(monthCursor)
  const monthLabel =
    language === 'vi'
      ? `Tháng ${monthCursor.getMonth() + 1}/${monthCursor.getFullYear()}`
      : monthCursor.toLocaleDateString('en-US', { month: 'long', year: 'numeric' })

  const expenseCategories = useMemo(
    () => categories.filter((c) => c.type === 'EXPENSE'),
    [categories]
  )

  const budgetRows = useMemo(() => {
    const spentByCat = new Map<string, number>()
    for (const tx of transactions) {
      if (tx.type !== 'EXPENSE' || !tx.categoryId) continue
      if (yearMonthKey(new Date(tx.transactionTimeMillis)) !== ym) continue
      const amt = convertMinorAmount(tx.amount, tx.currencyCode, baseCurrency, exchangeRatesToVnd)
      spentByCat.set(tx.categoryId, (spentByCat.get(tx.categoryId) ?? 0) + amt)
    }

    const catMap = new Map(expenseCategories.map((c) => [c.id, c]))
    return budgets
      .filter((b) => b.yearMonth === ym)
      .map((b) => {
        const cat = catMap.get(b.categoryId)
        if (!cat) return null
        const spent = spentByCat.get(b.categoryId) ?? 0
        const ratio = b.limitAmount > 0 ? spent / b.limitAmount : 0
        return { budget: b, category: cat, spent, ratio }
      })
      .filter((x): x is NonNullable<typeof x> => x !== null)
      .sort((a, b) => b.ratio - a.ratio)
  }, [budgets, transactions, expenseCategories, ym, baseCurrency, exchangeRatesToVnd])

  const totalLimit = budgetRows.reduce((s, r) => s + r.budget.limitAmount, 0)
  const totalSpent = budgetRows.reduce((s, r) => s + r.spent, 0)
  const overallRatio = totalLimit > 0 ? Math.min(1, totalSpent / totalLimit) : 0
  const baseSpec = getCurrencySpec(baseCurrency)

  const openCreate = (presetCatId?: string, presetLimitMinor?: number) => {
    setSelectedCatId(presetCatId ?? expenseCategories[0]?.id ?? '')
    setLimitText(presetLimitMinor ? formatMinorForInput(presetLimitMinor, baseCurrency) : '')
    setModalOpen(true)
  }

  const handleSave = (e: React.FormEvent) => {
    e.preventDefault()
    const limitMinor = parseMajorInputToMinor(limitText, baseCurrency)
    if (!selectedCatId || limitMinor <= 0) return
    upsertBudget(selectedCatId, ym, limitMinor)
    setModalOpen(false)
  }

  return (
    <div className="max-w-5xl mx-auto px-4 lg:px-8 pb-page-top pb-28 lg:pb-12 space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="pb-heading text-[var(--ink-primary)]">
          {tr('Ngân sách tháng', 'Monthly budgets')}
        </h1>

        <button
          type="button"
          onClick={() => openCreate()}
          className="pb-interactive inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-[var(--forest-deep)] text-white pb-sm font-semibold hover:bg-[var(--forest-mid)]"
        >
          <Plus size={16} />
          {tr('Đặt hạn mức', 'Set budget')}
        </button>
      </div>

      {/* Month Stepper + Overall Forest Budget Progress */}
      <section className="rounded-2xl bg-[var(--forest-deep)] text-white overflow-hidden">
        <div className="flex items-center justify-between px-4 py-3 border-b border-white/12">
          <button
            type="button"
            onClick={() => setMonthCursor((m) => new Date(m.getFullYear(), m.getMonth() - 1, 1))}
            className="pb-interactive p-1.5 rounded-lg text-white/80 hover:bg-white/10"
            aria-label={tr('Tháng trước', 'Previous month')}
          >
            <ChevronLeft size={20} />
          </button>
          <span className="pb-body font-bold tnum">{monthLabel}</span>
          <button
            type="button"
            onClick={() => setMonthCursor((m) => new Date(m.getFullYear(), m.getMonth() + 1, 1))}
            className="pb-interactive p-1.5 rounded-lg text-white/80 hover:bg-white/10"
            aria-label={tr('Tháng sau', 'Next month')}
          >
            <ChevronRight size={20} />
          </button>
        </div>

        <div className="p-5">
          <div className="flex flex-wrap items-baseline justify-between gap-2">
            <div>
              <div className="pb-sm text-white/75">{tr('Đã chi theo ngân sách', 'Budgeted spend')}</div>
              <div className="pb-display-amount mt-1">{formatMoney(totalSpent, baseCurrency)}</div>
            </div>
            <div className="text-right">
              <div className="pb-sm text-white/75">{tr('Tổng hạn mức', 'Total limit')}</div>
              <div className="tnum text-xl font-bold mt-1">{formatMoney(totalLimit, baseCurrency)}</div>
            </div>
          </div>

          <div className="mt-4 h-1.5 w-full rounded-full bg-white/15 overflow-hidden">
            <div
              className="h-full rounded-full pb-interactive"
              style={{
                width: `${Math.round(overallRatio * 100)}%`,
                backgroundColor: totalSpent > totalLimit && totalLimit > 0 ? '#FB7185' : '#45C486',
              }}
            />
          </div>
        </div>
      </section>

      {/* Budget List */}
      {budgetRows.length === 0 ? (
        <div className="bg-[var(--bg-surface)] rounded-2xl border border-[var(--border-hairline)] p-10 text-center">
          <p className="pb-body font-bold text-[var(--ink-primary)]">
            {tr('Chưa có hạn mức nào cho tháng này', 'No budgets set for this month')}
          </p>
          <p className="pb-sm text-[var(--ink-muted)] mt-1 max-w-md mx-auto">
            {tr(
              'Đặt hạn mức cho Ăn uống, Di chuyển hay Nhà ở để mở khóa mục tiêu chi tiêu mỗi ngày trên màn hình Hôm nay.',
              'Set limits for Food, Transport, or Housing to unlock your daily target on Today.'
            )}
          </p>
        </div>
      ) : (
        <div className="bg-[var(--bg-surface)] rounded-2xl border border-[var(--border-hairline)] divide-y divide-[var(--border-hairline)] overflow-hidden">
          {budgetRows.map(({ budget, category, spent, ratio }) => {
            const pct = Math.round(ratio * 100)
            const barColor =
              ratio >= 0.95 ? 'var(--expense)' : ratio >= 0.75 ? 'var(--warning)' : 'var(--accent)'
            const remaining = budget.limitAmount - spent
            return (
              <div key={budget.id} className="p-4 flex items-center gap-3.5">
                <CategoryIcon iconKey={category.iconKey} colorHex={category.colorHex} size={38} />
                <button
                  type="button"
                  onClick={() => openCreate(category.id, budget.limitAmount)}
                  className="min-w-0 flex-1 text-left"
                >
                  <div className="flex items-baseline justify-between gap-2">
                    <span className="pb-body font-bold text-[var(--ink-primary)] truncate">
                      {localizedCategoryName(category.name, language)}
                    </span>
                    <span className="tnum pb-body font-bold text-[var(--ink-primary)] shrink-0">
                      {formatMoney(spent, baseCurrency)}{' '}
                      <span className="pb-sm font-normal text-[var(--ink-muted)]">
                        / {formatMoney(budget.limitAmount, baseCurrency)}
                      </span>
                    </span>
                  </div>
                  <div className="mt-2 h-1.5 w-full rounded-full bg-[var(--bg-subtle)] overflow-hidden">
                    <div
                      className="h-full rounded-full pb-interactive"
                      style={{ width: `${Math.min(100, pct)}%`, backgroundColor: barColor }}
                    />
                  </div>
                  <div className="mt-1.5 flex items-center justify-between pb-sm text-[var(--ink-muted)] tnum">
                    <span>{pct}%</span>
                    <span className={remaining < 0 ? 'text-[var(--expense)] font-semibold' : ''}>
                      {remaining < 0
                        ? tr(`Vượt ${formatMoney(-remaining, baseCurrency)}`, `Over ${formatMoney(-remaining, baseCurrency)}`)
                        : tr(`Còn ${formatMoney(remaining, baseCurrency)}`, `${formatMoney(remaining, baseCurrency)} left`)}
                    </span>
                  </div>
                </button>
                <button
                  type="button"
                  onClick={() => deleteBudget(budget.id)}
                  className="pb-interactive p-2 rounded-lg text-[var(--ink-muted)] hover:text-[var(--expense)] hover:bg-red-50"
                  aria-label={tr('Xóa ngân sách', 'Delete budget')}
                >
                  <Trash2 size={17} />
                </button>
              </div>
            )
          })}
        </div>
      )}

      {/* Upsert Budget Modal */}
      {modalOpen && (
        <div
          className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-[#0B1F17]/55 backdrop-blur-[2px] p-0 sm:p-4"
          role="dialog"
          aria-modal="true"
        >
          <div className="pb-enter w-full sm:max-w-md bg-[var(--bg-surface)] rounded-t-3xl sm:rounded-2xl border border-[var(--border-hairline)] overflow-hidden">
            <div className="flex items-center justify-between px-5 py-4 border-b border-[var(--border-hairline)]">
              <h2 className="pb-heading text-[var(--ink-primary)]">
                {tr(`Đặt hạn mức (${monthLabel})`, `Set budget (${monthLabel})`)}
              </h2>
              <button
                type="button"
                onClick={() => setModalOpen(false)}
                className="p-2 rounded-lg text-[var(--ink-muted)] hover:bg-[var(--bg-subtle)]"
              >
                <X size={20} />
              </button>
            </div>
            <form onSubmit={handleSave} className="p-5 space-y-4">
              <div>
                <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1.5">
                  {tr('Danh mục chi tiêu', 'Expense category')}
                </label>
                <select
                  value={selectedCatId}
                  onChange={(e) => setSelectedCatId(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body text-[var(--ink-primary)]"
                >
                  {expenseCategories.map((c) => (
                    <option key={c.id} value={c.id}>
                      {localizedCategoryName(c.name, language)}
                    </option>
                  ))}
                </select>
              </div>
              <div>
                <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1.5">
                  {tr('Hạn mức tháng', 'Monthly limit')} ({baseSpec.code})
                </label>
                <input
                  type="text"
                  inputMode="decimal"
                  value={limitText}
                  onChange={(e) => setLimitText(e.target.value)}
                  placeholder={baseSpec.minorFactor === 1 ? '3000000' : '250'}
                  required
                  className="tnum w-full px-3.5 py-2.5 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body font-bold text-[var(--ink-primary)]"
                />
              </div>
              <div className="flex items-center gap-2.5 pt-2 pb-safe-bottom">
                <button
                  type="button"
                  onClick={() => setModalOpen(false)}
                  className="px-4 py-2.5 rounded-xl border border-[var(--border-hairline)] pb-body font-semibold text-[var(--ink-muted)]"
                >
                  {tr('Hủy', 'Cancel')}
                </button>
                <button
                  type="submit"
                  className="pb-interactive flex-1 py-2.5 rounded-xl bg-[var(--forest-deep)] text-white pb-body font-semibold hover:bg-[var(--forest-mid)]"
                >
                  {tr('Lưu ngân sách', 'Save budget')}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  )
}
