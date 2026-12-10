import { useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  Camera,
  Check,
  ChevronRight,
  Cloud,
  FileText,
  Pencil,
  Plus,
  RefreshCw,
  Settings,
  Sparkles,
  X,
} from 'lucide-react'
import { PocketFrogLogo } from '../components/PocketFrogLogo'
import { TransactionRow } from '../components/TransactionRow'
import { convertMinorAmount, formatMoney, localDateKey, yearMonthKey } from '../domain/currency'
import { localizedCategoryName, localizedWalletName } from '../domain/seed'
import type { QuickAddParseResult, Transaction } from '../domain/types'
import { usePocketBuddy } from '../state/PocketBuddyProvider'

export function TodayPage({
  onOpenNewTx,
  onEditTx,
  onEditQuickAdd,
  onOpenNoteImport,
  onOpenReceiptScan,
}: {
  onOpenNewTx: () => void
  onEditTx: (tx: Transaction) => void
  onEditQuickAdd: (parsed: QuickAddParseResult) => void
  onOpenNoteImport: () => void
  onOpenReceiptScan: () => void
}) {
  const navigate = useNavigate()
  const {
    language,
    tr,
    userName,
    baseCurrency,
    exchangeRatesToVnd,
    authSession,
    isCloudSyncing,
    syncCloudNow,
    accounts,
    accountsWithBalances,
    categories,
    transactions,
    budgets,
    parseQuickInput,
    saveTransaction,
  } = usePocketBuddy()

  const [quickInput, setQuickInput] = useState('')

  const now = new Date()
  const todayKey = localDateKey(now.getTime())
  const currentYm = yearMonthKey(now)
  const daysInMonth = new Date(now.getFullYear(), now.getMonth() + 1, 0).getDate()
  const remainingDays = Math.max(1, daysInMonth - now.getDate() + 1)

  const categoryMap = useMemo(() => new Map(categories.map((c) => [c.id, c])), [categories])
  const accountMap = useMemo(() => new Map(accounts.map((a) => [a.id, a])), [accounts])

  const totalNetWorth = useMemo(
    () =>
      accountsWithBalances.reduce(
        (sum, item) =>
          sum + convertMinorAmount(item.currentBalance, item.account.currencyCode, baseCurrency, exchangeRatesToVnd),
        0
      ),
    [accountsWithBalances, baseCurrency, exchangeRatesToVnd]
  )

  const todayTransactions = useMemo(
    () => transactions.filter((t) => localDateKey(t.transactionTimeMillis) === todayKey),
    [transactions, todayKey]
  )

  const { todayExpense, todayIncome, monthlyBudgetTotal, dailyTarget, remainingToday } = useMemo(() => {
    let tExp = 0
    let tInc = 0
    let monthExp = 0
    for (const tx of transactions) {
      const txYm = yearMonthKey(new Date(tx.transactionTimeMillis))
      const txDay = localDateKey(tx.transactionTimeMillis)
      const converted = convertMinorAmount(tx.amount, tx.currencyCode, baseCurrency, exchangeRatesToVnd)
      if (txDay === todayKey) {
        if (tx.type === 'EXPENSE') tExp += converted
        else if (tx.type === 'INCOME') tInc += converted
      }
      if (txYm === currentYm && tx.type === 'EXPENSE') {
        monthExp += converted
      }
    }
    const mBudget = budgets
      .filter((b) => b.yearMonth === currentYm)
      .reduce((sum, b) => sum + b.limitAmount, 0)
    const spentBeforeToday = Math.max(0, monthExp - tExp)
    const remBeforeToday = Math.max(0, mBudget - spentBeforeToday)
    const target = mBudget > 0 ? Math.floor(remBeforeToday / remainingDays) : 0
    return {
      todayExpense: tExp,
      todayIncome: tInc,
      monthlyBudgetTotal: mBudget,
      dailyTarget: target,
      remainingToday: target - tExp,
    }
  }, [transactions, budgets, todayKey, currentYm, remainingDays, baseCurrency, exchangeRatesToVnd])

  const parsedPreview = useMemo(() => {
    if (!quickInput.trim()) return null
    return parseQuickInput(quickInput, 'QUICK_TEXT')
  }, [quickInput, parseQuickInput])

  const progressRatio = dailyTarget > 0 ? Math.min(1, todayExpense / dailyTarget) : 0
  const isOverDaily = dailyTarget > 0 && todayExpense > dailyTarget

  const handleSaveQuick = () => {
    if (!parsedPreview || !parsedPreview.amount || !parsedPreview.suggestedAccount) return
    const targetAcc = parsedPreview.suggestedAccount
    const amtInWallet = convertMinorAmount(
      parsedPreview.amount,
      parsedPreview.currencyCode,
      targetAcc.currencyCode,
      exchangeRatesToVnd
    )
    const toAcc = parsedPreview.type === 'TRANSFER' ? parsedPreview.suggestedToAccount : null
    const toAmt =
      toAcc && toAcc.currencyCode !== targetAcc.currencyCode
        ? convertMinorAmount(amtInWallet, targetAcc.currencyCode, toAcc.currencyCode, exchangeRatesToVnd)
        : null

    saveTransaction({
      type: parsedPreview.type,
      amount: amtInWallet,
      currencyCode: targetAcc.currencyCode,
      accountId: targetAcc.id,
      toAccountId: toAcc?.id ?? null,
      toAmount: toAmt,
      categoryId: parsedPreview.type === 'TRANSFER' ? null : parsedPreview.suggestedCategory?.id ?? null,
      note: parsedPreview.note,
      transactionTimeMillis: parsedPreview.transactionTimeMillis,
      source: 'QUICK_TEXT',
    })
    setQuickInput('')
  }

  return (
    <div className="pb-28 lg:pb-12">
      {/* Full-Bleed Architectural Forest Green Band to y = 0 */}
      <section className="bg-[var(--forest-deep)] text-white pb-safe-top lg:rounded-b-3xl">
        <div className="max-w-5xl mx-auto px-5 pt-4 pb-6 lg:px-8 lg:pt-7 lg:pb-8">
          {/* Borderless Top Row */}
          <div className="flex items-center justify-between gap-3">
            <div className="flex items-center gap-2.5 min-w-0">
              <div className="lg:hidden">
                <PocketFrogLogo size={30} />
              </div>
              <h1 className="pb-heading text-white truncate">
                {userName
                  ? tr(`Chào ${userName}`, `Hi ${userName}`)
                  : 'PocketBuddy'}
              </h1>
            </div>

            <div className="flex items-center gap-1.5">
              <button
                type="button"
                onClick={onOpenNewTx}
                className="pb-interactive lg:hidden inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-[#45C486] text-[#0E291F] pb-sm font-bold hover:bg-[#5AD397]"
                aria-label={tr('Thêm giao dịch mới', 'Add transaction')}
              >
                <Plus size={16} strokeWidth={2.5} />
                <span>{tr('Ghi', 'Add')}</span>
              </button>
              {authSession && (
                <button
                  type="button"
                  onClick={() => void syncCloudNow(false)}
                  disabled={isCloudSyncing}
                  className="pb-interactive inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg text-white/85 hover:bg-white/10 pb-sm font-medium"
                  aria-label={tr('Đồng bộ Cloud', 'Sync Cloud')}
                >
                  <RefreshCw size={15} className={isCloudSyncing ? 'animate-spin' : ''} />
                  <span className="hidden sm:inline">{tr('Đồng bộ', 'Sync')}</span>
                </button>
              )}
              <button
                type="button"
                onClick={() => navigate('/settings')}
                className="pb-interactive p-2 rounded-lg text-white/85 hover:bg-white/10 lg:hidden"
                aria-label={tr('Cài đặt', 'Settings')}
              >
                <Settings size={19} />
              </button>
            </div>
          </div>

          {/* Oversized Primary Number + Clean 2-Column Ledger */}
          <div className="mt-5 grid grid-cols-1 md:grid-cols-[1.2fr_1fr] gap-5 md:gap-8 md:items-end">
            <div>
              <div className="pb-sm text-white/75 font-medium">
                {tr('Chi tiêu hôm nay', 'Spent today')}
              </div>
              <div className="pb-display-amount mt-1 text-white">
                {formatMoney(todayExpense, baseCurrency)}
              </div>
              {todayIncome > 0 && (
                <div className="tnum mt-1.5 pb-sm text-[#86EFAC] font-semibold">
                  {tr('Thu hôm nay: ', 'Income today: ')}+{formatMoney(todayIncome, baseCurrency)}
                </div>
              )}
            </div>

            <div className="grid grid-cols-2 gap-4 pt-4 md:pt-0 border-t border-white/12 md:border-t-0 md:border-l md:pl-8">
              <div>
                <div className="pb-sm text-white/70">{tr('Tổng số dư ví', 'Net balance')}</div>
                <div className="tnum mt-1 text-lg font-bold text-white">
                  {formatMoney(totalNetWorth, baseCurrency)}
                </div>
              </div>
              <div>
                <div className="pb-sm text-white/70">
                  {monthlyBudgetTotal > 0
                    ? tr('Hạn mức ngày', 'Daily target')
                    : tr('Ngân sách tháng', 'Monthly budget')}
                </div>
                {monthlyBudgetTotal > 0 ? (
                  <div className={`tnum mt-1 text-lg font-bold ${isOverDaily ? 'text-[#FDA4AF]' : 'text-[#86EFAC]'}`}>
                    {formatMoney(dailyTarget, baseCurrency)}
                  </div>
                ) : (
                  <button
                    type="button"
                    onClick={() => navigate('/budgets')}
                    className="pb-interactive mt-1 inline-flex items-center gap-1 pb-sm font-semibold text-[#86EFAC] hover:underline"
                  >
                    {tr('Đặt hạn mức', 'Set budget')}
                    <ChevronRight size={15} />
                  </button>
                )}
              </div>
            </div>
          </div>

          {/* Hairline 4px Daily Budget Progress Bar */}
          {monthlyBudgetTotal > 0 && (
            <div className="mt-5">
              <div className="h-1 w-full rounded-full bg-white/15 overflow-hidden">
                <div
                  className="h-full rounded-full pb-interactive"
                  style={{
                    width: `${Math.round(progressRatio * 100)}%`,
                    backgroundColor: isOverDaily ? '#FB7185' : '#45C486',
                  }}
                />
              </div>
              <div className="mt-2 flex items-center justify-between pb-sm text-white/75 tnum">
                <span>
                  {tr(`Còn ${remainingDays} ngày trong tháng`, `${remainingDays} days left this month`)}
                </span>
                <span className={isOverDaily ? 'text-[#FDA4AF] font-semibold' : 'text-[#86EFAC] font-semibold'}>
                  {isOverDaily
                    ? tr(`Vượt ${formatMoney(-remainingToday, baseCurrency)}`, `Over by ${formatMoney(-remainingToday, baseCurrency)}`)
                    : tr(`Còn ${formatMoney(remainingToday, baseCurrency)}`, `${formatMoney(remainingToday, baseCurrency)} left`)}
                </span>
              </div>
            </div>
          )}
        </div>
      </section>

      {/* Main Content Workspace */}
      <div className="max-w-5xl mx-auto px-4 lg:px-8 pt-5 space-y-6">
        {/* Cloud Notice for Offline Guest Users */}
        {!authSession && (
          <div className="flex flex-wrap items-center justify-between gap-3 px-4 py-3 rounded-xl bg-[var(--accent-soft)] border border-[var(--border-hairline)]">
            <div className="flex items-center gap-2.5 min-w-0">
              <Cloud size={18} className="text-[var(--forest-deep)] shrink-0" />
              <p className="pb-sm text-[var(--forest-deep)] font-medium">
                {tr(
                  'Đang dùng ngoại tuyến. Đăng nhập để đồng bộ chung với app Android và Neon Cloud.',
                  'Offline mode active. Sign in to sync with Android and Neon Cloud.'
                )}
              </p>
            </div>
            <button
              type="button"
              onClick={() => navigate('/settings')}
              className="pb-interactive pb-sm font-bold text-[var(--forest-deep)] hover:underline shrink-0"
            >
              {tr('Đăng nhập', 'Sign in')}
            </button>
          </div>
        )}

        {/* Quick-Add Bar + Note Import Action */}
        <section aria-label={tr('Nhập nhanh giao dịch', 'Quick add transaction')}>
          <div className="flex items-center gap-2">
            <div className="relative flex-1">
              <Sparkles
                size={18}
                className="absolute left-3.5 top-1/2 -translate-y-1/2 text-[var(--accent)] pointer-events-none"
              />
              <input
                type="text"
                value={quickInput}
                onChange={(e) => setQuickInput(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' && parsedPreview?.amount) {
                    e.preventDefault()
                    handleSaveQuick()
                  }
                }}
                placeholder={tr('Phở 55k, Tiền nhà 405eu, 13eu + 4.9eu...', 'Coffee 4.50€, Lunch 12$, Rent 405eu...')}
                className="w-full pl-10 pr-10 py-3 rounded-xl bg-[var(--bg-surface)] border border-[var(--border-hairline)] pb-body text-[var(--ink-primary)] placeholder:text-[var(--ink-muted)]/75 focus:outline-none focus:border-[var(--accent)]"
              />
              {quickInput && (
                <button
                  type="button"
                  onClick={() => setQuickInput('')}
                  className="absolute right-2.5 top-1/2 -translate-y-1/2 p-1.5 rounded-lg text-[var(--ink-muted)] hover:bg-[var(--bg-subtle)]"
                  aria-label={tr('Xóa nội dung', 'Clear text')}
                >
                  <X size={17} />
                </button>
              )}
            </div>

            <button
              type="button"
              onClick={onOpenReceiptScan}
              className="pb-interactive inline-flex items-center gap-2 px-3 py-3 rounded-xl bg-[var(--bg-surface)] border border-[var(--border-hairline)] pb-sm font-semibold text-[var(--forest-deep)] hover:bg-[var(--bg-subtle)] shrink-0"
              title={tr('Quét hóa đơn đa ngôn ngữ (AI)', 'Scan multilingual receipt (AI)')}
              aria-label={tr('Quét hóa đơn', 'Scan receipt')}
            >
              <Camera size={18} />
              <span className="hidden md:inline">{tr('Quét bill', 'Scan')}</span>
            </button>

            <button
              type="button"
              onClick={onOpenNoteImport}
              className="pb-interactive inline-flex items-center gap-2 px-3 py-3 rounded-xl bg-[var(--bg-surface)] border border-[var(--border-hairline)] pb-sm font-semibold text-[var(--forest-deep)] hover:bg-[var(--bg-subtle)] shrink-0"
              title={tr('Nhập nhiều dòng từ ghi chú', 'Bulk import from notes')}
              aria-label={tr('Nhập ghi chú', 'Import notes')}
            >
              <FileText size={18} />
              <span className="hidden md:inline">{tr('Ghi chú', 'Notes')}</span>
            </button>
          </div>

          {/* Live Quick-Add Parsed Preview */}
          {parsedPreview && (
            <div className="pb-enter mt-2.5 flex flex-wrap items-center justify-between gap-3 px-4 py-3 rounded-xl bg-[var(--bg-surface)] border border-[var(--accent)]/40">
              <div className="min-w-0 flex-1">
                <div className="flex items-baseline gap-2.5 flex-wrap">
                  <span className="pb-body font-bold text-[var(--ink-primary)]">
                    {parsedPreview.note}
                  </span>
                  {parsedPreview.amount ? (
                    <span
                      className={`tnum pb-body font-extrabold ${
                        parsedPreview.type === 'INCOME' ? 'text-[var(--income)]' : 'text-[var(--expense)]'
                      }`}
                    >
                      {parsedPreview.type === 'INCOME' ? '+' : '-'}
                      {formatMoney(parsedPreview.amount, parsedPreview.currencyCode)}
                    </span>
                  ) : (
                    <span className="pb-sm text-[var(--ink-muted)]">
                      {tr('Thêm số tiền để lưu (VD: 55k, 12eu)', 'Add an amount to save (e.g. 55k, 12eu)')}
                    </span>
                  )}
                </div>
                <div className="pb-sm text-[var(--ink-muted)] mt-0.5">
                  {[
                    parsedPreview.suggestedCategory
                      ? localizedCategoryName(parsedPreview.suggestedCategory.name, language)
                      : parsedPreview.type === 'TRANSFER'
                        ? tr('Chuyển ví', 'Transfer')
                        : null,
                    parsedPreview.suggestedAccount
                      ? localizedWalletName(parsedPreview.suggestedAccount.name, language)
                      : null,
                    parsedPreview.dateLabel,
                  ]
                    .filter(Boolean)
                    .join(' · ')}
                </div>
              </div>

              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => {
                    onEditQuickAdd(parsedPreview)
                    setQuickInput('')
                  }}
                  className="pb-interactive inline-flex items-center gap-1.5 px-3 py-2 rounded-lg border border-[var(--border-hairline)] pb-sm font-semibold text-[var(--ink-primary)] hover:bg-[var(--bg-subtle)]"
                >
                  <Pencil size={15} />
                  {tr('Sửa', 'Edit')}
                </button>
                <button
                  type="button"
                  disabled={!parsedPreview.amount || !parsedPreview.suggestedAccount}
                  onClick={handleSaveQuick}
                  className="pb-interactive inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg bg-[var(--forest-deep)] text-white pb-sm font-semibold hover:bg-[var(--forest-mid)] disabled:opacity-40"
                >
                  <Check size={16} />
                  {tr('Lưu ngay', 'Save')}
                </button>
              </div>
            </div>
          )}
        </section>

        {/* Two-column Workspace on Desktop: Today Ledger + Wallets Snapshot */}
        <div className="grid grid-cols-1 lg:grid-cols-[1.55fr_1fr] gap-6 items-start">
          {/* Today's Transactions Ledger */}
          <section>
            <div className="flex items-baseline justify-between mb-2.5 px-0.5">
              <h2 className="pb-heading text-[var(--ink-primary)]">
                {tr('Giao dịch hôm nay', "Today's activity")}
              </h2>
              <button
                type="button"
                onClick={() => navigate('/activity')}
                className="pb-interactive pb-sm font-semibold text-[var(--accent)] hover:underline"
              >
                {tr('Xem tất cả', 'View all')}
              </button>
            </div>

            {todayTransactions.length === 0 ? (
              <div className="bg-[var(--bg-surface)] rounded-2xl border border-[var(--border-hairline)] px-6 py-10 text-center">
                <div className="flex justify-center mb-3">
                  <PocketFrogLogo size={56} />
                </div>
                <p className="pb-body font-bold text-[var(--ink-primary)]">
                  {tr('Hôm nay chưa có giao dịch nào', 'No transactions logged today')}
                </p>
                <p className="pb-sm text-[var(--ink-muted)] mt-1 max-w-sm mx-auto">
                  {tr(
                    'Gõ nhanh phía trên, dán cả danh sách từ ghi chú, hoặc bấm nút bên dưới để thêm mới.',
                    'Type in Quick Add above, paste a list from your notes, or log a new transaction below.'
                  )}
                </p>
                <div className="mt-5 flex flex-wrap items-center justify-center gap-3">
                  <button
                    type="button"
                    onClick={onOpenNewTx}
                    className="pb-interactive inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[var(--forest-deep)] text-white pb-sm font-semibold hover:bg-[var(--forest-mid)]"
                  >
                    <Plus size={17} />
                    {tr('Ghi giao dịch mới', 'Log transaction')}
                  </button>
                </div>
              </div>
            ) : (
              <div className="bg-[var(--bg-surface)] rounded-2xl border border-[var(--border-hairline)] divide-y divide-[var(--border-hairline)] overflow-hidden">
                {todayTransactions.map((tx) => (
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
          </section>

          {/* Compact Wallets Snapshot Sidebar on Desktop & Below Fold on Mobile */}
          <section>
            <div className="flex items-baseline justify-between mb-2.5 px-0.5">
              <h2 className="pb-heading text-[var(--ink-primary)]">
                {tr('Các ví của bạn', 'Your wallets')}
              </h2>
              <button
                type="button"
                onClick={() => navigate('/wallets')}
                className="pb-interactive pb-sm font-semibold text-[var(--accent)] hover:underline"
              >
                {tr('Quản lý ví', 'Manage')}
              </button>
            </div>

            <div className="bg-[var(--bg-surface)] rounded-2xl border border-[var(--border-hairline)] divide-y divide-[var(--border-hairline)] overflow-hidden">
              {accountsWithBalances.map(({ account, currentBalance }) => {
                const isForeign = account.currencyCode !== baseCurrency
                const converted = isForeign
                  ? convertMinorAmount(currentBalance, account.currencyCode, baseCurrency, exchangeRatesToVnd)
                  : null
                return (
                  <button
                    key={account.id}
                    type="button"
                    onClick={() => navigate('/wallets')}
                    className="pb-interactive w-full flex items-center justify-between gap-3 px-4 py-3.5 text-left hover:bg-[var(--bg-subtle)]/70"
                  >
                    <div className="min-w-0">
                      <div className="pb-body font-semibold text-[var(--ink-primary)] truncate">
                        {localizedWalletName(account.name, language)}
                      </div>
                      <div className="pb-sm text-[var(--ink-muted)]">{account.currencyCode}</div>
                    </div>
                    <div className="text-right shrink-0">
                      <div className="tnum pb-body font-bold text-[var(--ink-primary)]">
                        {formatMoney(currentBalance, account.currencyCode)}
                      </div>
                      {converted !== null && (
                        <div className="tnum pb-sm text-[var(--ink-muted)]">
                          ≈ {formatMoney(converted, baseCurrency)}
                        </div>
                      )}
                    </div>
                  </button>
                )
              })}
            </div>
          </section>
        </div>
      </div>
    </div>
  )
}
