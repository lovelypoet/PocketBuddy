import { useRef, useState } from 'react'
import {
  Camera,
  CheckCircle2,
  ImagePlus,
  Languages,
  Loader2,
  Plus,
  ShieldCheck,
  TriangleAlert,
  X,
} from 'lucide-react'
import {
  convertMinorAmount,
  formatMoney,
  getCurrencySpec,
} from '../domain/currency'
import {
  parseReceiptOcrLines,
  SAMPLE_CARREFOUR_EUR,
  SAMPLE_ESSELUNGA_IT,
  SAMPLE_WINMART_VND,
  translateItemsWithOfflineGlossary,
  type OcrTextLine,
  type ReceiptParseResult,
} from '../domain/receiptParser'
import { localizedCategoryName, localizedWalletName } from '../domain/seed'
import { usePocketBuddy } from '../state/PocketBuddyProvider'

type OcrLangPack = 'vi' | 'eu_it_fr' | 'eu_de_es'

const OCR_PACK_LANGS: Record<OcrLangPack, string> = {
  vi: 'vie+eng',
  eu_it_fr: 'ita+fra+eng',
  eu_de_es: 'deu+spa+eng',
}

const LANG_LABELS_VI: Record<string, string> = {
  it: 'Tiếng Ý',
  fr: 'Tiếng Pháp',
  vi: 'Tiếng Việt',
  en: 'Tiếng Anh',
  de: 'Tiếng Đức',
  es: 'Tiếng Tây Ban Nha',
}

async function prepareImageForOcr(file: File): Promise<{ ocrDataUrl: string; previewUrl: string }> {
  const bitmapUrl = URL.createObjectURL(file)
  try {
    const img = await new Promise<HTMLImageElement>((resolve, reject) => {
      const el = new Image()
      el.onload = () => resolve(el)
      el.onerror = reject
      el.src = bitmapUrl
    })
    const maxDim = 1600
    const scale = Math.min(1, maxDim / Math.max(img.width, img.height))
    const w = Math.max(1, Math.round(img.width * scale))
    const h = Math.max(1, Math.round(img.height * scale))

    const previewCanvas = document.createElement('canvas')
    previewCanvas.width = w
    previewCanvas.height = h
    const pCtx = previewCanvas.getContext('2d')
    if (!pCtx) throw new Error('Canvas unavailable')
    pCtx.drawImage(img, 0, 0, w, h)
    const previewUrl = previewCanvas.toDataURL('image/jpeg', 0.85)

    // Enhanced grayscale + contrast copy for cleaner thermal receipt OCR in Tesseract WASM
    const ocrCanvas = document.createElement('canvas')
    ocrCanvas.width = w
    ocrCanvas.height = h
    const oCtx = ocrCanvas.getContext('2d')
    if (!oCtx) return { ocrDataUrl: previewUrl, previewUrl }
    try {
      oCtx.filter = 'grayscale(100%) contrast(132%)'
    } catch {
      // Fallback safely on browsers without CanvasRenderingContext2D.filter
    }
    oCtx.drawImage(img, 0, 0, w, h)
    const ocrDataUrl = ocrCanvas.toDataURL('image/png')
    return { ocrDataUrl, previewUrl }
  } finally {
    URL.revokeObjectURL(bitmapUrl)
  }
}

async function extractOcrLinesInBrowser(
  imageDataUrl: string,
  langs: string,
  onProgress: (status: string, pct: number) => void
): Promise<OcrTextLine[]> {
  const { createWorker } = await import('tesseract.js')
  const worker = await createWorker(langs, 1, {
    logger: (m) => {
      if (typeof m.progress === 'number') {
        onProgress(m.status ?? 'recognizing text', Math.round(m.progress * 100))
      }
    },
  })
  try {
    const { data } = await worker.recognize(imageDataUrl, {}, { blocks: true, text: true })
    const lines: OcrTextLine[] = []
    if (data.blocks && data.blocks.length > 0) {
      for (const block of data.blocks) {
        for (const para of block.paragraphs) {
          for (const line of para.lines) {
            const text = line.text.trim()
            if (!text) continue
            lines.push({
              text,
              left: line.bbox.x0,
              top: line.bbox.y0,
              right: line.bbox.x1,
              bottom: line.bbox.y1,
            })
          }
        }
      }
    }
    if (lines.length === 0 && data.text) {
      data.text
        .split(/\r?\n/)
        .map((s) => s.trim())
        .filter(Boolean)
        .forEach((text, idx) => {
          lines.push({
            text,
            left: 20,
            top: idx * 32,
            right: 680,
            bottom: idx * 32 + 24,
          })
        })
    }
    return lines
  } finally {
    await worker.terminate()
  }
}

export function ReceiptScanModal({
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
    exchangeRatesToVnd,
    createQuickCurrencyWallet,
    saveTransaction,
  } = usePocketBuddy()

  const cameraRef = useRef<HTMLInputElement | null>(null)
  const galleryRef = useRef<HTMLInputElement | null>(null)

  const [langPack, setLangPack] = useState<OcrLangPack>(baseCurrency === 'EUR' ? 'eu_it_fr' : 'vi')
  const [previewUrl, setPreviewUrl] = useState<string | null>(null)
  const [isScanning, setIsScanning] = useState(false)
  const [scanProgress, setScanProgress] = useState(0)
  const [scanStage, setScanStage] = useState('')
  const [errorMsg, setErrorMsg] = useState<string | null>(null)
  const [infoMsg, setInfoMsg] = useState<string | null>(null)
  const [activeSample, setActiveSample] = useState<string | null>(null)
  const [result, setResult] = useState<ReceiptParseResult | null>(null)
  const [selectedAccountId, setSelectedAccountId] = useState<string>('')
  const [selectedCategoryId, setSelectedCategoryId] = useState<string>('')
  const [noteOverride, setNoteOverride] = useState('')
  const [amountInput, setAmountInput] = useState('')

  if (!open) return null

  const expenseCategories = categories.filter((c) => c.type === 'EXPENSE')

  const applyParsedResult = (parsed: ReceiptParseResult) => {
    setResult(parsed)
    setNoteOverride(parsed.merchantName || '')
    setSelectedAccountId(parsed.suggestedAccountId ?? accounts[0]?.id ?? '')
    setSelectedCategoryId(parsed.suggestedCategoryId ?? expenseCategories[0]?.id ?? '')
    if (parsed.totalAmountMinor !== null && parsed.totalAmountMinor > 0) {
      const spec = getCurrencySpec(parsed.currencyCode)
      const major = parsed.totalAmountMinor / spec.minorFactor
      setAmountInput(spec.minorFactor > 1 ? major.toFixed(2) : String(Math.round(major)))
    } else {
      setAmountInput('')
    }
  }

  const handleFileSelected = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0]
    e.target.value = ''
    if (!file) return

    setErrorMsg(null)
    setInfoMsg(null)
    setResult(null)
    setActiveSample(null)
    setIsScanning(true)
    setScanProgress(5)
    setScanStage(tr('Đang xử lý ảnh trên thiết bị...', 'Preparing image on-device...'))

    try {
      const { ocrDataUrl, previewUrl: url } = await prepareImageForOcr(file)
      setPreviewUrl(url)

      const lines = await extractOcrLinesInBrowser(
        ocrDataUrl,
        OCR_PACK_LANGS[langPack],
        (status, pct) => {
          setScanProgress(Math.max(8, pct))
          if (status.includes('loading')) {
            setScanStage(tr('Đang tải bộ ngôn ngữ OCR (chỉ tải 1 lần đầu)...', 'Loading OCR language pack (cached locally)...'))
          } else if (status.includes('recognizing')) {
            setScanStage(tr(`Đang đọc chữ trên hóa đơn (${pct}%)...`, `Reading receipt text (${pct}%)...`))
          } else {
            setScanStage(tr('Đang khởi tạo bộ đọc OCR trên trình duyệt...', 'Initializing on-device OCR...'))
          }
        }
      )

      if (lines.length === 0) {
        setErrorMsg(
          tr(
            'Không đọc được chữ rõ ràng trên ảnh. Hãy chụp gần hóa đơn hơn và đủ ánh sáng nhé.',
            'No readable text detected. Try a sharper, well-lit photo.'
          )
        )
        return
      }

      const parsed = parseReceiptOcrLines(lines, categories, accounts, baseCurrency)
      applyParsedResult(parsed)
      if (!parsed.totalAmountMinor) {
        setErrorMsg(
          tr(
            `Đã đọc ${lines.length} dòng nhưng chưa rõ tổng tiền. Bạn có thể tự nhập số tiền ngay bên dưới hoặc đổi gói ngôn ngữ rồi quét lại.`,
            `Read ${lines.length} lines but couldn't detect the total. You can type the total below or switch language pack.`
          )
        )
      }
    } catch (err) {
      setErrorMsg(
        err instanceof Error
          ? err.message
          : tr('Không thể chạy OCR trên trình duyệt lúc này.', 'Could not run on-device browser OCR right now.')
      )
    } finally {
      setIsScanning(false)
    }
  }

  const handleSampleClick = (tag: 'winmart' | 'carrefour' | 'esselunga') => {
    setErrorMsg(null)
    setInfoMsg(null)
    setPreviewUrl(null)
    setActiveSample(tag)
    const sampleLines =
      tag === 'winmart'
        ? SAMPLE_WINMART_VND
        : tag === 'carrefour'
          ? SAMPLE_CARREFOUR_EUR
          : SAMPLE_ESSELUNGA_IT
    const parsed = parseReceiptOcrLines(sampleLines, categories, accounts, baseCurrency)
    applyParsedResult(parsed)
  }

  const handleTranslateOfflineGlossary = () => {
    if (!result || result.items.length === 0) return
    const { items: translated, translatedCount } = translateItemsWithOfflineGlossary(result.items, language)
    setResult({ ...result, items: translated })
    setInfoMsg(
      translatedCount > 0
        ? tr(
            `Đã dịch nhanh offline ${translatedCount}/${result.items.length} món siêu thị phổ biến (0đ, 100% trên máy)!`,
            `Translated ${translatedCount}/${result.items.length} common grocery items offline (100% on-device)!`
          )
        : tr(
            'Các món này chưa có trong từ điển siêu thị nhanh hoặc đã ở ngôn ngữ hiện tại.',
            'Items are already in your language or not in the quick offline grocery glossary.'
          )
    )
  }

  const parseEditedMinor = (): number | null => {
    if (!result) return null
    const cleaned = amountInput.replace(/\s+/g, '').replace(',', '.')
    const num = Number(cleaned)
    if (!Number.isFinite(num) || num <= 0) return result.totalAmountMinor
    const spec = getCurrencySpec(result.currencyCode)
    return Math.round(num * spec.minorFactor)
  }

  const handleSave = () => {
    if (!result) return
    const finalTotalMinor = parseEditedMinor()
    if (!finalTotalMinor || finalTotalMinor <= 0) return
    const targetAcc = accounts.find((a) => a.id === selectedAccountId) ?? accounts[0]
    if (!targetAcc) return

    const sameCurrency = result.currencyCode.toUpperCase() === targetAcc.currencyCode.toUpperCase()
    const amountInWallet = sameCurrency
      ? finalTotalMinor
      : convertMinorAmount(finalTotalMinor, result.currencyCode, targetAcc.currencyCode, exchangeRatesToVnd)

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
      note: noteOverride.trim() || result.merchantName || tr('Hóa đơn đã quét', 'Scanned receipt'),
      transactionTimeMillis: parsedMillis,
      source: 'OCR',
      items: result.items.map((it) => {
        const unitInWallet = sameCurrency
          ? it.unitPriceMinor
          : convertMinorAmount(it.unitPriceMinor, result.currencyCode, targetAcc.currencyCode, exchangeRatesToVnd)
        return {
          itemName: it.originalName && it.originalName !== it.name ? `${it.name} (${it.originalName})` : it.name,
          quantity: it.quantity,
          unitPrice: unitInWallet,
          lineTotal: unitInWallet,
        }
      }),
    })
    setResult(null)
    setPreviewUrl(null)
    setActiveSample(null)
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

  const editedMinor = parseEditedMinor()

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
            <div className="flex items-center gap-2">
              <h2 id="receipt-scan-title" className="pb-heading text-[var(--ink-primary)]">
                {tr('Quét hóa đơn', 'Scan receipt')}
              </h2>
              <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-[var(--accent-soft)] text-[var(--forest-deep)] text-xs font-bold">
                <ShieldCheck size={12} />
                {tr('Trên máy · 0đ', 'On-device · Free')}
              </span>
            </div>
            <p className="pb-sm text-[var(--ink-muted)] mt-0.5">
              {tr(
                'Đọc bill trực tiếp trên trình duyệt (Việt, Ý, Pháp, Đức, Anh) · Ảnh không gửi lên server',
                '100% browser-side OCR (VI, IT, FR, DE, EN) · Receipt photos never leave your device'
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

          {/* OCR Language Pack Selector */}
          <div>
            <div className="pb-sm font-semibold text-[var(--ink-muted)] mb-1.5">
              {tr('Ngôn ngữ trên hóa đơn:', 'Receipt language pack:')}
            </div>
            <div className="grid grid-cols-3 gap-1.5 p-1 rounded-xl bg-[var(--bg-subtle)]">
              {(
                [
                  { id: 'vi', label: tr('Việt / Anh', 'VI / EN') },
                  { id: 'eu_it_fr', label: tr('Ý / Pháp / Âu', 'IT / FR / EN') },
                  { id: 'eu_de_es', label: tr('Đức / TBN', 'DE / ES / EN') },
                ] as const
              ).map((opt) => (
                <button
                  key={opt.id}
                  type="button"
                  disabled={isScanning}
                  onClick={() => setLangPack(opt.id)}
                  className={`py-1.5 px-2 rounded-lg text-xs font-semibold transition-colors ${
                    langPack === opt.id
                      ? 'bg-[var(--bg-surface)] text-[var(--forest-deep)] shadow-xs'
                      : 'text-[var(--ink-muted)] hover:text-[var(--ink-primary)]'
                  }`}
                >
                  {opt.label}
                </button>
              ))}
            </div>
          </div>

          {/* Camera & Gallery Actions */}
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

          {/* One-Tap Multilingual Sample Receipts */}
          <div>
            <div className="pb-sm text-[var(--ink-muted)] mb-1.5">
              {tr('Hoặc thử nhanh hóa đơn mẫu:', 'Or preview a multilingual sample receipt:')}
            </div>
            <div className="grid grid-cols-3 gap-2">
              {(
                [
                  { id: 'winmart', label: 'WinMart+ (VND)' },
                  { id: 'carrefour', label: 'Carrefour (FR)' },
                  { id: 'esselunga', label: 'Esselunga (Ý)' },
                ] as const
              ).map((s) => (
                <button
                  key={s.id}
                  type="button"
                  disabled={isScanning}
                  onClick={() => handleSampleClick(s.id)}
                  className={`pb-interactive py-2 px-2 rounded-xl border text-xs font-semibold truncate ${
                    activeSample === s.id
                      ? 'bg-[var(--accent-soft)] border-[var(--forest-deep)] text-[var(--forest-deep)]'
                      : 'bg-[var(--bg-canvas)] border-[var(--border-hairline)] text-[var(--ink-primary)] hover:bg-[var(--bg-subtle)]'
                  }`}
                >
                  {s.label}
                </button>
              ))}
            </div>
          </div>

          {previewUrl && (
            <div className="rounded-xl overflow-hidden border border-[var(--border-hairline)] bg-[var(--bg-canvas)] max-h-44 flex justify-center">
              <img
                src={previewUrl}
                alt={tr('Ảnh hóa đơn', 'Receipt preview')}
                className="max-h-44 object-contain"
              />
            </div>
          )}

          {isScanning && (
            <div className="p-4 rounded-xl bg-[var(--bg-subtle)] space-y-2.5">
              <div className="flex items-center gap-2.5">
                <Loader2 size={18} className="animate-spin text-[var(--forest-deep)] shrink-0" />
                <span className="pb-sm font-semibold text-[var(--ink-primary)]">{scanStage}</span>
              </div>
              <div className="h-2 rounded-full bg-[var(--border-hairline)] overflow-hidden">
                <div
                  className="h-full bg-[var(--forest-deep)] transition-all duration-200"
                  style={{ width: `${Math.min(100, Math.max(8, scanProgress))}%` }}
                />
              </div>
            </div>
          )}

          {infoMsg && (
            <div className="p-3 rounded-xl bg-[var(--accent-soft)]/70 border border-[var(--forest-deep)]/20 pb-sm text-[var(--forest-deep)] font-medium">
              {infoMsg}
            </div>
          )}

          {errorMsg && (
            <div className="p-3.5 rounded-xl bg-amber-50 border border-amber-200 pb-sm text-amber-900 font-medium">
              {errorMsg}
            </div>
          )}

          {result && (
            <div className="space-y-4">
              {/* Extracted Total & Merchant */}
              <div className="p-4 rounded-xl bg-[var(--forest-deep)] text-white">
                <div className="flex items-center justify-between gap-2 pb-sm text-white/75">
                  <span>
                    {langDisplay ? tr(`Nhận diện: ${langDisplay}`, `Detected: ${langDisplay}`) : result.currencyCode}
                  </span>
                  {result.transactionDate && <span className="tnum">{result.transactionDate}</span>}
                </div>
                <div className="pb-display-amount mt-1">
                  {editedMinor
                    ? formatMoney(editedMinor, result.currencyCode)
                    : tr('Chưa rõ tổng tiền', 'Total not found')}
                </div>
                {result.merchantName && (
                  <div className="pb-body font-semibold text-white/90 mt-1">{result.merchantName}</div>
                )}
                {result.totalMethod === 'SMART_MAX_AMOUNT' && (
                  <div className="mt-2 inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg bg-amber-400/20 text-amber-100 text-xs font-medium">
                    <TriangleAlert size={13} />
                    {tr(
                      'Ước tính từ số lớn nhất hợp lệ (đã lọc tiền khách đưa/tiền thừa) — hãy kiểm tra lại',
                      'Estimated from largest valid amount (cash tendered/change excluded) — please verify'
                    )}
                  </div>
                )}
              </div>

              {/* Editable Amount, Merchant, Wallet & Category */}
              <div className="space-y-3">
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <div>
                    <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1">
                      {tr(`Tổng tiền (${result.currencyCode})`, `Total (${result.currencyCode})`)}
                    </label>
                    <input
                      type="text"
                      inputMode="decimal"
                      value={amountInput}
                      onChange={(e) => setAmountInput(e.target.value)}
                      placeholder="0"
                      className="w-full px-3.5 py-2 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body font-bold tnum text-[var(--ink-primary)]"
                    />
                  </div>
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
              </div>

              {/* Line Items + 1-Tap Offline Glossary Translate */}
              {result.items.length > 0 && (
                <div>
                  <div className="flex items-center justify-between gap-2 mb-2">
                    <div className="pb-sm font-bold text-[var(--ink-primary)] flex items-center gap-1.5">
                      <span>{tr(`Chi tiết món hàng (${result.items.length})`, `Line items (${result.items.length})`)}</span>
                      {result.totalAmountMinor !== null &&
                        result.items.reduce((s, i) => s + i.unitPriceMinor, 0) === result.totalAmountMinor && (
                          <CheckCircle2 size={14} className="text-[var(--accent)]" />
                        )}
                    </div>
                    <button
                      type="button"
                      onClick={handleTranslateOfflineGlossary}
                      className="pb-interactive inline-flex items-center gap-1 px-2.5 py-1 rounded-full bg-[var(--accent-soft)] text-[var(--forest-deep)] text-xs font-semibold"
                    >
                      <Languages size={13} />
                      {tr('Dịch nhanh món hàng', 'Quick translate')}
                    </button>
                  </div>
                  <div className="rounded-xl border border-[var(--border-hairline)] divide-y divide-[var(--border-hairline)] overflow-hidden">
                    {result.items.map((item, idx) => (
                      <div key={`${item.name}-${idx}`} className="px-3.5 py-2.5 flex items-baseline justify-between gap-3">
                        <div className="min-w-0 flex-1">
                          <div className="pb-sm font-semibold text-[var(--ink-primary)]">{item.name}</div>
                          {item.originalName && item.originalName !== item.name && (
                            <div className="text-xs text-[var(--ink-muted)] truncate">{item.originalName}</div>
                          )}
                        </div>
                        <span className="tnum pb-sm font-bold text-[var(--ink-primary)] shrink-0">
                          {formatMoney(item.unitPriceMinor, result.currencyCode)}
                        </span>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </div>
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
            disabled={!editedMinor || editedMinor <= 0 || isScanning}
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
