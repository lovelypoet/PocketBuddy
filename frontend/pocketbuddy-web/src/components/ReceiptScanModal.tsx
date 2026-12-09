import { useRef, useState } from 'react'
import { Camera, ImagePlus, Loader2, Plus, Sparkles, X } from 'lucide-react'
import {
  convertMinorAmount,
  formatMoney,
  normalizeVietnamese,
} from '../domain/currency'
import { localizedCategoryName, localizedWalletName } from '../domain/seed'
import type { ReceiptOcrApiResponse } from '../services/api'
import { usePocketBuddy } from '../state/PocketBuddyProvider'

const LANG_LABELS_VI: Record<string, string> = {
  it: 'Tiếng Ý',
  fr: 'Tiếng Pháp',
  vi: 'Tiếng Việt',
  en: 'Tiếng Anh',
  de: 'Tiếng Đức',
  es: 'Tiếng Tây Ban Nha',
  ja: 'Tiếng Nhật',
  ko: 'Tiếng Hàn',
  zh: 'Tiếng Trung',
}

async function compressImageFile(file: File): Promise<{ base64: string; previewUrl: string }> {
  const bitmapUrl = URL.createObjectURL(file)
  try {
    const img = await new Promise<HTMLImageElement>((resolve, reject) => {
      const el = new Image()
      el.onload = () => resolve(el)
      el.onerror = reject
      el.src = bitmapUrl
    })
    const maxDim = 1400
    const scale = Math.min(1, maxDim / Math.max(img.width, img.height))
    const w = Math.max(1, Math.round(img.width * scale))
    const h = Math.max(1, Math.round(img.height * scale))
    const canvas = document.createElement('canvas')
    canvas.width = w
    canvas.height = h
    const ctx = canvas.getContext('2d')
    if (!ctx) throw new Error('Canvas unavailable')
    ctx.drawImage(img, 0, 0, w, h)
    const dataUrl = canvas.toDataURL('image/jpeg', 0.82)
    const base64 = dataUrl.split(',')[1] ?? ''
    return { base64, previewUrl: dataUrl }
  } finally {
    URL.revokeObjectURL(bitmapUrl)
  }
}

export function ReceiptScanModal({
  open,
  onClose,
  onOpenAuth,
}: {
  open: boolean
  onClose: () => void
  onOpenAuth: () => void
}) {
  const {
    language,
    tr,
    authSession,
    accounts,
    categories,
    baseCurrency,
    exchangeRatesToVnd,
    createQuickCurrencyWallet,
    saveTransaction,
    scanReceiptImage,
  } = usePocketBuddy()

  const cameraRef = useRef<HTMLInputElement | null>(null)
  const galleryRef = useRef<HTMLInputElement | null>(null)

  const [previewUrl, setPreviewUrl] = useState<string | null>(null)
  const [isScanning, setIsScanning] = useState(false)
  const [errorMsg, setErrorMsg] = useState<string | null>(null)
  const [result, setResult] = useState<ReceiptOcrApiResponse | null>(null)
  const [selectedAccountId, setSelectedAccountId] = useState<string>('')
  const [selectedCategoryId, setSelectedCategoryId] = useState<string>('')
  const [noteOverride, setNoteOverride] = useState('')

  if (!open) return null

  const expenseCategories = categories.filter((c) => c.type === 'EXPENSE')

  const handleFileSelected = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0]
    e.target.value = ''
    if (!file) return

    setErrorMsg(null)
    setResult(null)
    setIsScanning(true)
    try {
      const { base64, previewUrl: url } = await compressImageFile(file)
      setPreviewUrl(url)
      const ocr = await scanReceiptImage(base64, 'image/jpeg')
      setResult(ocr)
      setNoteOverride(ocr.merchantName || '')

      const matchingWallet = accounts.find(
        (a) => a.currencyCode.toUpperCase() === ocr.currencyCode.toUpperCase()
      )
      setSelectedAccountId(matchingWallet?.id ?? accounts[0]?.id ?? '')

      const matchedCat = ocr.suggestedCategoryName
        ? expenseCategories.find(
            (c) =>
              normalizeVietnamese(c.name) === normalizeVietnamese(ocr.suggestedCategoryName!) ||
              normalizeVietnamese(localizedCategoryName(c.name, 'en')) ===
                normalizeVietnamese(ocr.suggestedCategoryName!)
          )
        : undefined
      setSelectedCategoryId(matchedCat?.id ?? expenseCategories[0]?.id ?? '')
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : tr('Quét hóa đơn thất bại.', 'Receipt scan failed.'))
    } finally {
      setIsScanning(false)
    }
  }

  const handleSave = () => {
    if (!result || !result.totalAmountMinor) return
    const targetAcc = accounts.find((a) => a.id === selectedAccountId) ?? accounts[0]
    if (!targetAcc) return

    const amountInWallet =
      result.currencyCode.toUpperCase() === targetAcc.currencyCode.toUpperCase()
        ? result.totalAmountMinor
        : convertMinorAmount(
            result.totalAmountMinor,
            result.currencyCode,
            targetAcc.currencyCode,
            exchangeRatesToVnd
          )

    const parsedMillis = result.transactionDate
      ? Date.parse(`${result.transactionDate}T12:00:00`) || Date.now()
      : Date.now()

    saveTransaction({
      type: 'EXPENSE',
      amount: amountInWallet,
      currencyCode: targetAcc.currencyCode,
      accountId: targetAcc.id,
      categoryId: selectedCategoryId || null,
      merchantName: result.merchantName,
      note: noteOverride.trim() || result.merchantName || tr('Hóa đơn quét AI', 'Scanned receipt'),
      transactionTimeMillis: parsedMillis,
      source: 'OCR',
      items: result.items.map((it) => ({
        itemName:
          it.translatedName && it.translatedName !== it.originalName
            ? `${it.translatedName} (${it.originalName})`
            : it.translatedName || it.originalName,
        quantity: it.quantity,
        unitPrice:
          result.currencyCode.toUpperCase() === targetAcc.currencyCode.toUpperCase()
            ? it.unitPriceMinor
            : convertMinorAmount(it.unitPriceMinor, result.currencyCode, targetAcc.currencyCode, exchangeRatesToVnd),
        lineTotal:
          result.currencyCode.toUpperCase() === targetAcc.currencyCode.toUpperCase()
            ? it.lineTotalMinor
            : convertMinorAmount(it.lineTotalMinor, result.currencyCode, targetAcc.currencyCode, exchangeRatesToVnd),
      })),
    })
    setResult(null)
    setPreviewUrl(null)
    onClose()
  }

  const hasMatchingWallet = result
    ? accounts.some((a) => a.currencyCode.toUpperCase() === result.currencyCode.toUpperCase())
    : true

  const langDisplay = result?.detectedLanguage
    ? language === 'vi'
      ? LANG_LABELS_VI[result.detectedLanguage] ?? result.detectedLanguage.toUpperCase()
      : result.detectedLanguage.toUpperCase()
    : null

  return (
    <div
      className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-[#0B1F17]/55 backdrop-blur-[2px] p-0 sm:p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="receipt-scan-title"
    >
      <div className="pb-enter w-full sm:max-w-xl max-h-[92dvh] flex flex-col bg-[var(--bg-surface)] rounded-t-3xl sm:rounded-2xl overflow-hidden border border-[var(--border-hairline)]">
        <div className="flex items-center justify-between px-5 py-4 border-b border-[var(--border-hairline)]">
          <div>
            <h2 id="receipt-scan-title" className="pb-heading text-[var(--ink-primary)]">
              {tr('Quét hóa đơn đa ngôn ngữ', 'Multilingual receipt scanner')}
            </h2>
            <p className="pb-sm text-[var(--ink-muted)]">
              {tr(
                'Đọc & dịch hóa đơn tiếng Ý, Pháp, Anh, Nhật, Việt bằng Gemini AI',
                'Read & translate Italian, French, Japanese, Vietnamese receipts with Gemini AI'
              )}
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

        <div className="flex-1 overflow-y-auto px-5 py-4 space-y-4">
          <input
            ref={cameraRef}
            type="file"
            accept="image/*"
            capture="environment"
            onChange={handleFileSelected}
            className="hidden"
          />
          <input
            ref={galleryRef}
            type="file"
            accept="image/*"
            onChange={handleFileSelected}
            className="hidden"
          />

          {!authSession ? (
            <div className="p-5 rounded-2xl bg-[var(--accent-soft)]/70 border border-[var(--border-hairline)] text-center space-y-3">
              <p className="pb-body font-semibold text-[var(--forest-deep)]">
                {tr(
                  'Đăng nhập để quét & dịch hóa đơn đa ngôn ngữ bằng Gemini AI',
                  'Sign in to scan & translate multilingual receipts with Gemini AI'
                )}
              </p>
              <button
                type="button"
                onClick={() => {
                  onClose()
                  onOpenAuth()
                }}
                className="pb-interactive px-4 py-2.5 rounded-xl bg-[var(--forest-deep)] text-white pb-sm font-semibold"
              >
                {tr('Đăng nhập ngay', 'Sign in now')}
              </button>
            </div>
          ) : (
            <>
              <div className="grid grid-cols-2 gap-2.5">
                <button
                  type="button"
                  disabled={isScanning}
                  onClick={() => cameraRef.current?.click()}
                  className="pb-interactive inline-flex items-center justify-center gap-2 py-3 px-3 rounded-xl bg-[var(--forest-deep)] text-white pb-sm font-semibold hover:bg-[var(--forest-mid)] disabled:opacity-50"
                >
                  <Camera size={18} />
                  {tr('Chụp hóa đơn', 'Take photo')}
                </button>
                <button
                  type="button"
                  disabled={isScanning}
                  onClick={() => galleryRef.current?.click()}
                  className="pb-interactive inline-flex items-center justify-center gap-2 py-3 px-3 rounded-xl border border-[var(--border-hairline)] bg-[var(--bg-canvas)] text-[var(--ink-primary)] pb-sm font-semibold hover:bg-[var(--bg-subtle)] disabled:opacity-50"
                >
                  <ImagePlus size={18} />
                  {tr('Chọn từ ảnh', 'Choose image')}
                </button>
              </div>

              {previewUrl && (
                <div className="rounded-xl overflow-hidden border border-[var(--border-hairline)] bg-[var(--bg-canvas)] max-h-48 flex justify-center">
                  <img
                    src={previewUrl}
                    alt={tr('Ảnh hóa đơn', 'Receipt preview')}
                    className="max-h-48 object-contain"
                  />
                </div>
              )}

              {isScanning && (
                <div className="py-6 flex flex-col items-center justify-center gap-2 text-center">
                  <Loader2 size={24} className="animate-spin text-[var(--accent)]" />
                  <p className="pb-sm font-semibold text-[var(--ink-primary)]">
                    {tr('Đang đọc chữ và dịch các món hàng...', 'Reading & translating receipt items...')}
                  </p>
                </div>
              )}

              {errorMsg && (
                <div className="p-3.5 rounded-xl bg-red-50 border border-red-200 pb-sm text-red-900 font-medium">
                  {errorMsg}
                </div>
              )}

              {result && (
                <div className="space-y-4">
                  {/* Extracted Total & Merchant */}
                  <div className="p-4 rounded-xl bg-[var(--forest-deep)] text-white">
                    <div className="flex items-center justify-between gap-2 pb-sm text-white/75">
                      <span className="inline-flex items-center gap-1.5">
                        <Sparkles size={14} />
                        {langDisplay ? tr(`Nhận diện: ${langDisplay}`, `Detected: ${langDisplay}`) : 'Gemini AI'}
                      </span>
                      {result.transactionDate && <span className="tnum">{result.transactionDate}</span>}
                    </div>
                    <div className="pb-display-amount mt-1">
                      {result.totalAmountMinor
                        ? formatMoney(result.totalAmountMinor, result.currencyCode)
                        : tr('Chưa rõ tổng tiền', 'Total not found')}
                    </div>
                    {result.merchantName && (
                      <div className="pb-body font-semibold text-white/90 mt-1">{result.merchantName}</div>
                    )}
                  </div>

                  {/* Editable Note, Wallet & Category */}
                  <div className="space-y-3">
                    <div>
                      <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1">
                        {tr('Tên cửa hàng / Ghi chú', 'Merchant / Note')}
                      </label>
                      <input
                        type="text"
                        value={noteOverride}
                        onChange={(e) => setNoteOverride(e.target.value)}
                        className="w-full px-3.5 py-2 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body text-[var(--ink-primary)]"
                      />
                    </div>

                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                      <div>
                        <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1">
                          {tr('Ví thanh toán', 'Wallet')}
                        </label>
                        <div className="flex items-center gap-2">
                          <select
                            value={selectedAccountId}
                            onChange={(e) => setSelectedAccountId(e.target.value)}
                            className="flex-1 px-3 py-2 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-sm font-semibold text-[var(--ink-primary)]"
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
                              onClick={() => setSelectedAccountId(createQuickCurrencyWallet(result.currencyCode))}
                              className="pb-interactive inline-flex items-center gap-1 px-2.5 py-2 rounded-xl bg-[var(--accent-soft)] text-[var(--forest-deep)] pb-sm font-semibold shrink-0"
                            >
                              <Plus size={14} />
                              {result.currencyCode}
                            </button>
                          )}
                        </div>
                      </div>

                      <div>
                        <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1">
                          {tr('Danh mục', 'Category')}
                        </label>
                        <select
                          value={selectedCategoryId}
                          onChange={(e) => setSelectedCategoryId(e.target.value)}
                          className="w-full px-3 py-2 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-sm font-semibold text-[var(--ink-primary)]"
                        >
                          {expenseCategories.map((c) => (
                            <option key={c.id} value={c.id}>
                              {localizedCategoryName(c.name, language)}
                            </option>
                          ))}
                        </select>
                      </div>
                    </div>

                    {!hasMatchingWallet && (
                      <p className="pb-sm text-[var(--ink-muted)]">
                        {tr(
                          `Hóa đơn tính bằng ${result.currencyCode}. Bạn có thể tạo nhanh ví ${result.currencyCode} hoặc tự quy đổi sang ${baseCurrency}.`,
                          `Receipt is in ${result.currencyCode}. Create a ${result.currencyCode} wallet or auto-convert to ${baseCurrency}.`
                        )}
                      </p>
                    )}
                  </div>

                  {/* Translated Line Items */}
                  {result.items.length > 0 && (
                    <div>
                      <div className="pb-sm font-bold text-[var(--ink-primary)] mb-2">
                        {tr(`Chi tiết món hàng đã dịch (${result.items.length})`, `Translated items (${result.items.length})`)}
                      </div>
                      <div className="rounded-xl border border-[var(--border-hairline)] divide-y divide-[var(--border-hairline)] overflow-hidden">
                        {result.items.map((item, idx) => (
                          <div key={`${item.originalName}-${idx}`} className="px-3.5 py-2.5 flex items-baseline justify-between gap-3">
                            <div className="min-w-0 flex-1">
                              <div className="pb-sm font-semibold text-[var(--ink-primary)]">
                                {item.quantity !== 1 ? `${item.quantity}x ` : ''}
                                {item.translatedName}
                              </div>
                              {item.originalName && item.originalName !== item.translatedName && (
                                <div className="pb-sm text-[var(--ink-muted)] truncate">{item.originalName}</div>
                              )}
                            </div>
                            <span className="tnum pb-sm font-bold text-[var(--ink-primary)] shrink-0">
                              {formatMoney(item.lineTotalMinor, result.currencyCode)}
                            </span>
                          </div>
                        ))}
                      </div>
                    </div>
                  )}
                </div>
              )}
            </>
          )}
        </div>

        <div className="flex items-center gap-2.5 px-5 py-3.5 border-t border-[var(--border-hairline)] bg-[var(--bg-surface)] pb-safe-bottom">
          <button
            type="button"
            onClick={onClose}
            className="px-4 py-3 rounded-xl border border-[var(--border-hairline)] pb-body font-semibold text-[var(--ink-muted)]"
          >
            {tr('Hủy', 'Cancel')}
          </button>
          <button
            type="button"
            disabled={!result?.totalAmountMinor || isScanning}
            onClick={handleSave}
            className="pb-interactive flex-1 py-3 rounded-xl bg-[var(--forest-deep)] text-white pb-body font-semibold hover:bg-[var(--forest-mid)] disabled:opacity-45"
          >
            {tr('Lưu giao dịch hóa đơn', 'Save receipt transaction')}
          </button>
        </div>
      </div>
    </div>
  )
}
