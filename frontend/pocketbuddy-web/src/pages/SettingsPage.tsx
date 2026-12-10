import { useRef, useState } from 'react'
import { Download, LogIn, LogOut, Plus, RefreshCw, Smartphone, Trash2, Upload } from 'lucide-react'
import { formatTimeHm, SUPPORTED_CURRENCIES } from '../domain/currency'
import { localizedCategoryName } from '../domain/seed'
import type { CategoryType } from '../domain/types'
import { usePocketBuddy } from '../state/PocketBuddyProvider'

export function SettingsPage({
  onOpenAuth,
}: {
  onOpenAuth: () => void
}) {
  const {
    language,
    setLanguage,
    tr,
    userName,
    baseCurrency,
    cycleStartDay,
    exchangeRatesToVnd,
    isSyncingRates,
    refreshExchangeRates,
    authSession,
    lastCloudSyncAtMillis,
    isCloudSyncing,
    syncCloudNow,
    logout,
    categories,
    saveCategory,
    deleteCategory,
    updateProfile,
    exportBackupJson,
    importBackupJson,
    showToast,
  } = usePocketBuddy()

  const [displayNameInput, setDisplayNameInput] = useState(userName)
  const [currencyInput, setCurrencyInput] = useState(baseCurrency)
  const [cycleDayInput, setCycleDayInput] = useState(String(cycleStartDay))
  const [newCatName, setNewCatName] = useState('')
  const [newCatType, setNewCatType] = useState<CategoryType>('EXPENSE')
  const importInputRef = useRef<HTMLInputElement | null>(null)

  const handleSaveProfile = (e: React.FormEvent) => {
    e.preventDefault()
    updateProfile(displayNameInput, currencyInput, Number.parseInt(cycleDayInput, 10) || 1)
  }

  const handleExport = () => {
    const json = exportBackupJson()
    const blob = new Blob([json], { type: 'application/json' })
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = `pocketbuddy-backup-${new Date().toISOString().slice(0, 10)}.json`
    a.click()
    URL.revokeObjectURL(url)
    showToast(tr('Đã tải xuống file sao lưu JSON', 'Backup JSON downloaded'))
  }

  const handleImportFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0]
    if (!file) return
    const text = await file.text()
    const res = importBackupJson(text)
    if (res.ok) {
      showToast(tr(`Khôi phục thành công (${res.count} giao dịch)`, `Restored ${res.count} transactions`))
    } else {
      showToast(tr('File sao lưu JSON không hợp lệ', 'Invalid backup JSON file'), 'error')
    }
    e.target.value = ''
  }

  return (
    <div className="max-w-3xl mx-auto px-4 lg:px-8 pb-page-top pb-28 lg:pb-12 space-y-6">
      <h1 className="pb-heading text-[var(--ink-primary)]">{tr('Cài đặt', 'Settings')}</h1>

      {/* 1. Account & Cloud Sync */}
      <section className="bg-[var(--bg-surface)] rounded-2xl border border-[var(--border-hairline)] p-5 space-y-4">
        <h2 className="pb-body font-bold text-[var(--ink-primary)]">
          {tr('Tài khoản & Đồng bộ Cloud', 'Account & Cloud Sync')}
        </h2>

        {authSession ? (
          <div className="space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <div className="pb-body font-bold text-[var(--ink-primary)]">
                  {authSession.user.displayName || authSession.user.email}
                </div>
                <div className="pb-sm text-[var(--ink-muted)]">{authSession.user.email}</div>
                {lastCloudSyncAtMillis > 0 && (
                  <div className="tnum pb-sm text-[var(--accent)] font-medium mt-0.5">
                    {tr(
                      `Đồng bộ gần nhất lúc ${formatTimeHm(lastCloudSyncAtMillis)}`,
                      `Last synced at ${formatTimeHm(lastCloudSyncAtMillis)}`
                    )}
                  </div>
                )}
              </div>

              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => void syncCloudNow(false)}
                  disabled={isCloudSyncing}
                  className="pb-interactive inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-[var(--forest-deep)] text-white pb-sm font-semibold hover:bg-[var(--forest-mid)] disabled:opacity-55"
                >
                  <RefreshCw size={15} className={isCloudSyncing ? 'animate-spin' : ''} />
                  {tr('Đồng bộ ngay', 'Sync now')}
                </button>
                <button
                  type="button"
                  onClick={() => void logout()}
                  className="pb-interactive inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl border border-[var(--border-hairline)] pb-sm font-semibold text-[var(--expense)] hover:bg-red-50"
                >
                  <LogOut size={15} />
                  {tr('Đăng xuất', 'Sign out')}
                </button>
              </div>
            </div>
          </div>
        ) : (
          <div className="flex flex-wrap items-center justify-between gap-3">
            <p className="pb-sm text-[var(--ink-muted)] max-w-md">
              {tr(
                'Đăng nhập bằng Email, Gmail hoặc Facebook để đồng bộ toàn bộ ví và giao dịch chung với app Android trên Neon Cloud.',
                'Sign in with Email, Google, or Facebook to sync wallets and transactions with your Android app via Neon Cloud.'
              )}
            </p>
            <button
              type="button"
              onClick={onOpenAuth}
              className="pb-interactive inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[var(--forest-deep)] text-white pb-sm font-semibold hover:bg-[var(--forest-mid)]"
            >
              <LogIn size={16} />
              {tr('Đăng nhập / Tạo tài khoản', 'Sign in / Sign up')}
            </button>
          </div>
        )}
      </section>

      {/* 2. Install on iPhone (iOS PWA Guide) */}
      <section className="bg-[var(--accent-soft)]/70 rounded-2xl border border-[var(--border-hairline)] p-5 flex items-start gap-3.5">
        <Smartphone size={22} className="text-[var(--forest-deep)] shrink-0 mt-0.5" />
        <div>
          <h2 className="pb-body font-bold text-[var(--forest-deep)]">
            {tr('Cài thành ứng dụng trên iPhone (iOS)', 'Install as an app on iPhone (iOS)')}
          </h2>
          <p className="pb-sm text-[var(--ink-primary)] mt-1">
            {tr(
              'Mở trang này bằng Safari trên iPhone, bấm nút Chia sẻ ở thanh dưới rồi chọn "Thêm vào Màn hình chính". Biểu tượng PocketFrog sẽ xuất hiện ngoài màn hình và mở toàn màn hình như ứng dụng thật.',
              'Open this page in Safari on iPhone, tap Share at the bottom bar, and choose "Add to Home Screen". PocketBuddy will launch full-screen like a native app.'
            )}
          </p>
        </div>
      </section>

      {/* 3. Language & Profile Preferences */}
      <section className="bg-[var(--bg-surface)] rounded-2xl border border-[var(--border-hairline)] p-5 space-y-5">
        <div className="flex items-center justify-between gap-3">
          <h2 className="pb-body font-bold text-[var(--ink-primary)]">
            {tr('Ngôn ngữ hiển thị', 'Display language')}
          </h2>
          <div
            role="tablist"
            className="inline-flex p-1 rounded-xl bg-[var(--bg-subtle)] border border-[var(--border-hairline)]"
          >
            {(
              [
                { code: 'vi', label: 'Tiếng Việt' },
                { code: 'en', label: 'English' },
              ] as const
            ).map((opt) => (
              <button
                key={opt.code}
                type="button"
                role="tab"
                aria-selected={language === opt.code}
                onClick={() => setLanguage(opt.code)}
                className={`pb-interactive px-3 py-1.5 rounded-lg pb-sm font-semibold ${
                  language === opt.code
                    ? 'bg-[var(--bg-surface)] text-[var(--forest-deep)] shadow-xs'
                    : 'text-[var(--ink-muted)]'
                }`}
              >
                {opt.label}
              </button>
            ))}
          </div>
        </div>

        <form onSubmit={handleSaveProfile} className="space-y-4 pt-4 border-t border-[var(--border-hairline)]">
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <div>
              <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1">
                {tr('Tên hiển thị', 'Display name')}
              </label>
              <input
                type="text"
                value={displayNameInput}
                onChange={(e) => setDisplayNameInput(e.target.value)}
                className="w-full px-3 py-2 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body text-[var(--ink-primary)]"
              />
            </div>

            <div>
              <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1">
                {tr('Tiền tệ chính', 'Primary currency')}
              </label>
              <select
                value={currencyInput}
                onChange={(e) => setCurrencyInput(e.target.value)}
                className="w-full px-3 py-2 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body text-[var(--ink-primary)]"
              >
                {SUPPORTED_CURRENCIES.map((c) => (
                  <option key={c.code} value={c.code}>
                    {c.code} ({c.symbol})
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1">
                {tr('Ngày đầu chu kỳ', 'Cycle start day')}
              </label>
              <input
                type="number"
                min={1}
                max={28}
                value={cycleDayInput}
                onChange={(e) => setCycleDayInput(e.target.value)}
                className="tnum w-full px-3 py-2 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body text-[var(--ink-primary)]"
              />
            </div>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-3">
            <button
              type="button"
              onClick={() => void refreshExchangeRates(true)}
              disabled={isSyncingRates}
              className="pb-interactive inline-flex items-center gap-1.5 pb-sm font-semibold text-[var(--accent)] hover:underline"
            >
              <RefreshCw size={14} className={isSyncingRates ? 'animate-spin' : ''} />
              {tr(
                `Cập nhật tỷ giá (1 EUR ≈ ${Math.round(exchangeRatesToVnd.EUR ?? 27500).toLocaleString('vi-VN')}đ)`,
                `Refresh rates (1 EUR ≈ ${Math.round(exchangeRatesToVnd.EUR ?? 27500).toLocaleString('en-US')} VND)`
              )}
            </button>

            <button
              type="submit"
              className="pb-interactive px-4 py-2 rounded-xl bg-[var(--forest-deep)] text-white pb-sm font-semibold hover:bg-[var(--forest-mid)]"
            >
              {tr('Lưu hồ sơ', 'Save profile')}
            </button>
          </div>
        </form>
      </section>

      {/* 4. Custom Categories */}
      <section className="bg-[var(--bg-surface)] rounded-2xl border border-[var(--border-hairline)] p-5 space-y-4">
        <h2 className="pb-body font-bold text-[var(--ink-primary)]">
          {tr('Danh mục thu chi', 'Categories')}
        </h2>

        <form
          onSubmit={(e) => {
            e.preventDefault()
            if (!newCatName.trim()) return
            saveCategory({
              name: newCatName,
              type: newCatType,
              iconKey: newCatType === 'INCOME' ? 'attach_money' : 'shopping_bag',
              colorHex: newCatType === 'INCOME' ? 0xff2e7d32 : 0xff1f4e3d,
            })
            setNewCatName('')
          }}
          className="flex flex-wrap items-center gap-2"
        >
          <input
            type="text"
            value={newCatName}
            onChange={(e) => setNewCatName(e.target.value)}
            placeholder={tr('Tên danh mục mới...', 'New category name...')}
            className="flex-1 min-w-[160px] px-3.5 py-2 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-sm text-[var(--ink-primary)]"
          />
          <select
            value={newCatType}
            onChange={(e) => setNewCatType(e.target.value as CategoryType)}
            className="px-3 py-2 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-sm text-[var(--ink-primary)]"
          >
            <option value="EXPENSE">{tr('Chi tiêu', 'Expense')}</option>
            <option value="INCOME">{tr('Thu nhập', 'Income')}</option>
          </select>
          <button
            type="submit"
            className="pb-interactive inline-flex items-center gap-1 px-3.5 py-2 rounded-xl bg-[var(--forest-deep)] text-white pb-sm font-semibold"
          >
            <Plus size={15} />
            {tr('Thêm', 'Add')}
          </button>
        </form>

        <div className="divide-y divide-[var(--border-hairline)] border-t border-[var(--border-hairline)]">
          {categories.map((cat) => (
            <div key={cat.id} className="flex items-center justify-between py-2.5">
              <div className="pb-sm text-[var(--ink-primary)] font-medium">
                {localizedCategoryName(cat.name, language)}
                <span className="text-[var(--ink-muted)] ml-2">
                  ({cat.type === 'INCOME' ? tr('Thu', 'Income') : tr('Chi', 'Expense')})
                </span>
              </div>
              {!cat.isDefault && (
                <button
                  type="button"
                  onClick={() => deleteCategory(cat.id)}
                  className="p-1.5 text-[var(--ink-muted)] hover:text-[var(--expense)]"
                  aria-label={tr('Xóa danh mục', 'Delete category')}
                >
                  <Trash2 size={15} />
                </button>
              )}
            </div>
          ))}
        </div>
      </section>

      {/* 5. JSON Backup */}
      <section className="bg-[var(--bg-surface)] rounded-2xl border border-[var(--border-hairline)] p-5 space-y-3">
        <h2 className="pb-body font-bold text-[var(--ink-primary)]">
          {tr('Sao lưu & Khôi phục JSON', 'JSON Backup & Restore')}
        </h2>
        <input
          ref={importInputRef}
          type="file"
          accept=".json,application/json"
          onChange={handleImportFile}
          className="hidden"
        />
        <div className="flex flex-wrap items-center gap-2.5">
          <button
            type="button"
            onClick={handleExport}
            className="pb-interactive inline-flex items-center gap-2 px-3.5 py-2 rounded-xl border border-[var(--border-hairline)] bg-[var(--bg-canvas)] pb-sm font-semibold text-[var(--ink-primary)] hover:bg-[var(--bg-subtle)]"
          >
            <Download size={16} />
            {tr('Xuất file sao lưu', 'Export JSON')}
          </button>
          <button
            type="button"
            onClick={() => importInputRef.current?.click()}
            className="pb-interactive inline-flex items-center gap-2 px-3.5 py-2 rounded-xl border border-[var(--border-hairline)] bg-[var(--bg-canvas)] pb-sm font-semibold text-[var(--ink-primary)] hover:bg-[var(--bg-subtle)]"
          >
            <Upload size={16} />
            {tr('Nhập từ file sao lưu', 'Import JSON')}
          </button>
        </div>
      </section>
    </div>
  )
}
