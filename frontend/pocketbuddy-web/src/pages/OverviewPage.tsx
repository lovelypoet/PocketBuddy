import { useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ChevronLeft, ChevronRight } from 'lucide-react'
import {
  argbLongToCssHex,
  convertMinorAmount,
  formatMoney,
  localDateKey,
} from '../domain/currency'
import { localizedCategoryName } from '../domain/seed'
import type { Transaction } from '../domain/types'
import { usePocketBuddy } from '../state/PocketBuddyProvider'
import { TransactionRow } from '../components/TransactionRow'

function startOfMondayWeek(date: Date): Date {
  const d = new Date(date.getFullYear(), date.getMonth(), date.getDate())
  const diff = (d.getDay() + 6) % 7
  d.setDate(d.getDate() - diff)
  return d
}

export function OverviewPage({
  onEditTx,
}: {
  onEditTx: (tx: Transaction) => void
}) {
  const navigate = useNavigate()
  const {
    language,
    tr,
    baseCurrency,
    exchangeRatesToVnd,
    accounts,
    categories,
    transactions,
  } = usePocketBuddy()

  const [mode, setMode] = useState<'MONTH' | 'WEEK'>('MONTH')
  const [monthCursor, setMonthCursor] = useState(() => {
    const n = new Date()
    return new Date(n.getFullYear(), n.getMonth(), 1)
  })
  const [weekStart, setWeekStart] = useState(() => startOfMondayWeek(new Date()))
  const [selectedDayKey, setSelectedDayKey] = useState<string | null>(null)

  const categoryMap = useMemo(() => new Map(categories.map((c) => [c.id, c])), [categories])
  const accountMap = useMemo(() => new Map(accounts.map((a) => [a.id, a])), [accounts])

  const { startDate, endDate, periodLabel, periodDays } = useMemo(() => {
    if (mode === 'MONTH') {
      const start = new Date(monthCursor.getFullYear(), monthCursor.getMonth(), 1, 0, 0, 0, 0)
      const end = new Date(monthCursor.getFullYear(), monthCursor.getMonth() + 1, 0, 23, 59, 59, 999)
      const totalDays = end.getDate()
      const days = Array.from({ length: totalDays }, (_, i) => new Date(start.getFullYear(), start.getMonth(), i + 1))
      const label =
        language === 'vi'
          ? `Tháng ${start.getMonth() + 1}/${start.getFullYear()}`
          : start.toLocaleDateString('en-US', { month: 'long', year: 'numeric' })
      return { startDate: start, endDate: end, periodLabel: label, periodDays: days }
    }
    const start = new Date(weekStart.getFullYear(), weekStart.getMonth(), weekStart.getDate(), 0, 0, 0, 0)
    const end = new Date(start.getFullYear(), start.getMonth(), start.getDate() + 6, 23, 59, 59, 999)
    const days = Array.from({ length: 7 }, (_, i) => new Date(start.getFullYear(), start.getMonth(), start.getDate() + i))
    const fmt = (d: Date) => `${String(d.getDate()).padStart(2, '0')}/${String(d.getMonth() + 1).padStart(2, '0')}`
    return { startDate: start, endDate: end, periodLabel: `${fmt(start)} - ${fmt(end)}`, periodDays: days }
  }, [mode, monthCursor, weekStart, language])

  const summary = useMemo(() => {
    const startMs = startDate.getTime()
    const endMs = endDate.getTime()
    let totalIncome = 0
    let totalExpense = 0
    const byCategory = new Map<string, { amount: number; count: number }>()
    const byDayExpense = new Map<string, number>()

    for (const tx of transactions) {
      if (tx.transactionTimeMillis < startMs || tx.transactionTimeMillis > endMs) continue
      const converted = convertMinorAmount(tx.amount, tx.currencyCode, baseCurrency, exchangeRatesToVnd)
      const dayKey = localDateKey(tx.transactionTimeMillis)
      if (tx.type === 'INCOME') {
        totalIncome += converted
      } else if (tx.type === 'EXPENSE') {
        totalExpense += converted
        byDayExpense.set(dayKey, (byDayExpense.get(dayKey) ?? 0) + converted)
        const catId = tx.categoryId ?? 'uncategorized'
        const prev = byCategory.get(catId) ?? { amount: 0, count: 0 }
        byCategory.set(catId, { amount: prev.amount + converted, count: prev.count + 1 })
      }
    }

    const breakdown = Array.from(byCategory.entries())
      .map(([catId, stats]) => ({
        category: categoryMap.get(catId) ?? null,
        categoryId: catId,
        amount: stats.amount,
        count: stats.count,
        ratio: totalExpense > 0 ? stats.amount / totalExpense : 0,
      }))
      .sort((a, b) => b.amount - a.amount)

    return { totalIncome, totalExpense, net: totalIncome - totalExpense, breakdown, byDayExpense }
  }, [transactions, startDate, endDate, baseCurrency, exchangeRatesToVnd, categoryMap])

  const selectedDayTransactions = useMemo(() => {
    if (!selectedDayKey) return []
    return transactions.filter((t) => localDateKey(t.transactionTimeMillis) === selectedDayKey)
  }, [transactions, selectedDayKey])

  const stepPeriod = (delta: number) => {
    setSelectedDayKey(null)
    if (mode === 'MONTH') {
      setMonthCursor((prev) => new Date(prev.getFullYear(), prev.getMonth() + delta, 1))
    } else {
      setWeekStart((prev) => new Date(prev.getFullYear(), prev.getMonth(), prev.getDate() + delta * 7))
    }
  }

  // Donut chart segments
  const donutSegments = useMemo(() => {
    const r = 49
    const c = 2 * Math.PI * r
    let offset = 0
    return summary.breakdown.slice(0, 7).map((item) => {
      const len = item.ratio * c
      const seg = {
        key: item.categoryId,
        color: argbLongToCssHex(item.category?.colorHex ?? 0xff4c645a),
        dashArray: `${Math.max(0, len - 2)} ${c}`,
        dashOffset: -offset,
      }
      offset += len
      return seg
    })
  }, [summary.breakdown])

  const maxDayExpense = useMemo(() => {
    let max = 0
    periodDays.forEach((d) => {
      const val = summary.byDayExpense.get(localDateKey(d.getTime())) ?? 0
      if (val > max) max = val
    })
    return max
  }, [periodDays, summary.byDayExpense])

  const weekdayLabels = language === 'vi' ? ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'] : ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']

  return (
    <div className="max-w-5xl mx-auto px-4 lg:px-8 pb-page-top pb-28 lg:pb-12 space-y-6">
      {/* Header + Segmented Period Switcher */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="pb-heading text-[var(--ink-primary)]">
          {tr('Tổng quan chi tiêu', 'Spending overview')}
        </h1>

        <div className="flex items-center gap-3">
          <div
            role="tablist"
            className="inline-flex p-1 rounded-xl bg-[var(--bg-subtle)] border border-[var(--border-hairline)]"
          >
            {(
              [
                { key: 'MONTH', label: tr('Tháng', 'Month') },
                { key: 'WEEK', label: tr('Tuần', 'Week') },
              ] as const
            ).map((opt) => (
              <button
                key={opt.key}
                type="button"
                role="tab"
                aria-selected={mode === opt.key}
                onClick={() => {
                  setMode(opt.key)
                  setSelectedDayKey(null)
                }}
                className={`pb-interactive px-3.5 py-1.5 rounded-lg pb-sm font-semibold ${
                  mode === opt.key
                    ? 'bg-[var(--bg-surface)] text-[var(--forest-deep)] shadow-xs'
                    : 'text-[var(--ink-muted)] hover:text-[var(--ink-primary)]'
                }`}
              >
                {opt.label}
              </button>
            ))}
          </div>
        </div>
      </div>

      {/* Period Stepper + Flat 3-Column KPI Strip */}
      <section className="bg-[var(--bg-surface)] rounded-2xl border border-[var(--border-hairline)] overflow-hidden">
        <div className="flex items-center justify-between px-4 py-3 border-b border-[var(--border-hairline)]">
          <button
            type="button"
            onClick={() => stepPeriod(-1)}
            className="pb-interactive p-1.5 rounded-lg text-[var(--ink-muted)] hover:bg-[var(--bg-subtle)]"
            aria-label={tr('Kỳ trước', 'Previous period')}
          >
            <ChevronLeft size={20} />
          </button>
          <span className="pb-body font-bold text-[var(--ink-primary)] tnum">{periodLabel}</span>
          <button
            type="button"
            onClick={() => stepPeriod(1)}
            className="pb-interactive p-1.5 rounded-lg text-[var(--ink-muted)] hover:bg-[var(--bg-subtle)]"
            aria-label={tr('Kỳ sau', 'Next period')}
          >
            <ChevronRight size={20} />
          </button>
        </div>

        <div className="grid grid-cols-3 divide-x divide-[var(--border-hairline)]">
          <div className="p-4">
            <div className="pb-sm text-[var(--ink-muted)]">{tr('Chi tiêu', 'Expense')}</div>
            <div className="tnum mt-1 pb-body sm:text-lg font-extrabold text-[var(--expense)]">
              {formatMoney(summary.totalExpense, baseCurrency)}
            </div>
          </div>
          <div className="p-4">
            <div className="pb-sm text-[var(--ink-muted)]">{tr('Thu nhập', 'Income')}</div>
            <div className="tnum mt-1 pb-body sm:text-lg font-extrabold text-[var(--income)]">
              {formatMoney(summary.totalIncome, baseCurrency)}
            </div>
          </div>
          <div className="p-4">
            <div className="pb-sm text-[var(--ink-muted)]">{tr('Chênh lệch', 'Net')}</div>
            <div
              className={`tnum mt-1 pb-body sm:text-lg font-extrabold ${
                summary.net >= 0 ? 'text-[var(--forest-deep)]' : 'text-[var(--expense)]'
              }`}
            >
              {formatMoney(summary.net, baseCurrency, true)}
            </div>
          </div>
        </div>
      </section>

      {/* Main Analytics Grid */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6 items-start">
        {/* Category Breakdown Donut + Ranked Bars */}
        <section className="bg-[var(--bg-surface)] rounded-2xl border border-[var(--border-hairline)] p-5">
          <h2 className="pb-heading text-[var(--ink-primary)] mb-4">
            {tr('Phân bổ theo danh mục', 'Spending by category')}
          </h2>

          {summary.breakdown.length === 0 ? (
            <p className="pb-body text-[var(--ink-muted)] py-8 text-center">
              {tr('Chưa có khoản chi nào trong kỳ này.', 'No expenses recorded in this period.')}
            </p>
          ) : (
            <div className="space-y-5">
              <div className="flex items-center justify-center py-2">
                <div className="relative w-48 h-48">
                  <svg viewBox="0 0 120 120" className="w-full h-full -rotate-90" aria-hidden="true">
                    <circle cx="60" cy="60" r="49" fill="none" stroke="#EDF3F0" strokeWidth="11" />
                    {donutSegments.map((seg) => (
                      <circle
                        key={seg.key}
                        cx="60"
                        cy="60"
                        r="49"
                        fill="none"
                        stroke={seg.color}
                        strokeWidth="11"
                        strokeDasharray={seg.dashArray}
                        strokeDashoffset={seg.dashOffset}
                        strokeLinecap="butt"
                      />
                    ))}
                  </svg>
                  <div className="absolute inset-0 flex flex-col items-center justify-center text-center px-6">
                    <span className="pb-sm text-[var(--ink-muted)]">{tr('Tổng chi', 'Total')}</span>
                    <span className="tnum pb-body font-extrabold text-[var(--ink-primary)] leading-tight mt-0.5">
                      {formatMoney(summary.totalExpense, baseCurrency)}
                    </span>
                  </div>
                </div>
              </div>

              <div className="divide-y divide-[var(--border-hairline)]">
                {summary.breakdown.map((item) => {
                  const pct = Math.round(item.ratio * 100)
                  const colorHex = argbLongToCssHex(item.category?.colorHex ?? 0xff4c645a)
                  const name = item.category
                    ? localizedCategoryName(item.category.name, language)
                    : tr('Chưa phân loại', 'Uncategorized')
                  return (
                    <button
                      key={item.categoryId}
                      type="button"
                      onClick={() => navigate(`/activity?category=${encodeURIComponent(item.categoryId)}`)}
                      className="pb-interactive w-full py-3 text-left hover:bg-[var(--bg-subtle)]/50 px-1 rounded-lg"
                    >
                      <div className="flex items-baseline justify-between gap-2">
                        <span className="flex items-center gap-2 min-w-0">
                          <span
                            className="w-2.5 h-2.5 rounded-full shrink-0"
                            style={{ backgroundColor: colorHex }}
                          />
                          <span className="pb-body font-semibold text-[var(--ink-primary)] truncate">
                            {name}
                          </span>
                          <span className="pb-sm text-[var(--ink-muted)] tnum">({item.count})</span>
                        </span>
                        <span className="tnum pb-body font-bold text-[var(--ink-primary)] shrink-0">
                          {formatMoney(item.amount, baseCurrency)}
                          <span className="pb-sm font-medium text-[var(--ink-muted)] ml-1.5">{pct}%</span>
                        </span>
                      </div>
                      <div className="mt-2 h-1.5 w-full rounded-full bg-[var(--bg-subtle)] overflow-hidden">
                        <div
                          className="h-full rounded-full"
                          style={{ width: `${Math.max(3, pct)}%`, backgroundColor: colorHex }}
                        />
                      </div>
                    </button>
                  )
                })}
              </div>
            </div>
          )}
        </section>

        {/* Daily Activity Chart / Calendar */}
        <section className="bg-[var(--bg-surface)] rounded-2xl border border-[var(--border-hairline)] p-5 space-y-4">
          <div className="flex items-baseline justify-between">
            <h2 className="pb-heading text-[var(--ink-primary)]">
              {mode === 'WEEK' ? tr('Chi tiêu từng ngày trong tuần', 'Daily spending this week') : tr('Lịch chi tiêu theo ngày', 'Daily spending calendar')}
            </h2>
          </div>

          {mode === 'WEEK' ? (
            <div className="grid grid-cols-7 gap-2 items-end h-48 pt-4">
              {periodDays.map((d, idx) => {
                const key = localDateKey(d.getTime())
                const val = summary.byDayExpense.get(key) ?? 0
                const heightPct = maxDayExpense > 0 ? Math.max(val > 0 ? 10 : 3, Math.round((val / maxDayExpense) * 100)) : 3
                const isSelected = selectedDayKey === key
                return (
                  <button
                    key={key}
                    type="button"
                    onClick={() => setSelectedDayKey(isSelected ? null : key)}
                    className="pb-interactive flex flex-col items-center justify-end h-full gap-1.5 group"
                  >
                    <div className="w-full flex-1 flex items-end justify-center">
                      <div
                        className="w-full max-w-[30px] rounded-t-lg pb-interactive"
                        style={{
                          height: `${heightPct}%`,
                          backgroundColor: isSelected
                            ? 'var(--forest-deep)'
                            : val > 0
                              ? '#45C486'
                              : '#DCE6E1',
                        }}
                      />
                    </div>
                    <span className={`pb-sm font-semibold ${isSelected ? 'text-[var(--forest-deep)]' : 'text-[var(--ink-muted)]'}`}>
                      {weekdayLabels[idx]}
                    </span>
                    <span className="tnum pb-sm text-[var(--ink-muted)]">{d.getDate()}</span>
                  </button>
                )
              })}
            </div>
          ) : (
            <div>
              <div className="grid grid-cols-7 gap-1 mb-1.5 text-center">
                {weekdayLabels.map((w) => (
                  <span key={w} className="pb-sm font-semibold text-[var(--ink-muted)]">
                    {w}
                  </span>
                ))}
              </div>
              <div className="grid grid-cols-7 gap-1.5">
                {Array.from({ length: (periodDays[0].getDay() + 6) % 7 }).map((_, i) => (
                  <div key={`pad-${i}`} />
                ))}
                {periodDays.map((d) => {
                  const key = localDateKey(d.getTime())
                  const val = summary.byDayExpense.get(key) ?? 0
                  const intensity = maxDayExpense > 0 ? val / maxDayExpense : 0
                  const isSelected = selectedDayKey === key
                  const bg = isSelected
                    ? 'bg-[var(--forest-deep)] text-white'
                    : intensity > 0.6
                      ? 'bg-[#1F4E3D]/20 text-[var(--forest-deep)]'
                      : intensity > 0
                        ? 'bg-[var(--accent-soft)] text-[var(--forest-deep)]'
                        : 'bg-[var(--bg-canvas)] text-[var(--ink-muted)]'
                  return (
                    <button
                      key={key}
                      type="button"
                      onClick={() => setSelectedDayKey(isSelected ? null : key)}
                      className={`pb-interactive aspect-square rounded-xl flex flex-col items-center justify-center tnum pb-sm font-semibold ${bg}`}
                    >
                      <span>{d.getDate()}</span>
                      {val > 0 && (
                        <span
                          className={`w-1.5 h-1.5 rounded-full mt-0.5 ${
                            isSelected ? 'bg-[#86EFAC]' : 'bg-[var(--accent)]'
                          }`}
                        />
                      )}
                    </button>
                  )
                })}
              </div>
            </div>
          )}

          {selectedDayKey && (
            <div className="pt-3 border-t border-[var(--border-hairline)]">
              <div className="pb-sm font-semibold text-[var(--ink-muted)] mb-2">
                {tr(`Giao dịch ngày ${selectedDayKey.split('-').reverse().join('/')}`, `Activity on ${selectedDayKey}`)}
              </div>
              {selectedDayTransactions.length === 0 ? (
                <p className="pb-sm text-[var(--ink-muted)]">
                  {tr('Không có giao dịch trong ngày này.', 'No transactions on this day.')}
                </p>
              ) : (
                <div className="rounded-xl border border-[var(--border-hairline)] divide-y divide-[var(--border-hairline)] overflow-hidden">
                  {selectedDayTransactions.map((tx) => (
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
              )}
            </div>
          )}
        </section>
      </div>
    </div>
  )
}
