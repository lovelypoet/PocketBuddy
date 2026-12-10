import { useRef, useState } from 'react'
import {
  Camera,
  Check,
  ImagePlus,
  Languages,
  Loader2,
  Minus,
  Plus,
  ShieldCheck,
  Trash2,
  TriangleAlert,
  Users,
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
import {
  buildSplitTransactionItems,
  calculateReceiptSplit,
  clampGroup,
  clampQuantity,
  fromParsedReceiptItems,
  itemLineTotalMinor,
  itemMyShareMinor,
  type EditableReceiptItem,
  type ReceiptSplitMode,
  type ReceiptSplitSaveMode,
} from '../domain/receiptSplit'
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
  const customItemSeq = useRef(100)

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
  const [manualBillInput, setManualBillInput] = useState('')

  // Editable items & group bill-splitting state
  const [editableItems, setEditableItems] = useState<EditableReceiptItem[]>([])
  const [initialItemsSumMinor, setInitialItemsSumMinor] = useState(0)
  const [splitMode, setSplitMode] = useState<ReceiptSplitMode>('EVEN')
  const [groupSize, setGroupSize] = useState(1)
  const [saveMode, setSaveMode] = useState<ReceiptSplitSaveMode>('MY_SHARE_ONLY')
  const [showAddItem, setShowAddItem] = useState(false)
  const [newItemName, setNewItemName] = useState('')
  const [newItemPrice, setNewItemPrice] = useState('')

  if (!open) return null

  const expenseCategories = categories.filter((c) => c.type === 'EXPENSE')

  const applyParsedResult = (parsed: ReceiptParseResult) => {
    setResult(parsed)
    const unpacked = fromParsedReceiptItems(parsed.items)
    setEditableItems(unpacked)
    setInitialItemsSumMinor(unpacked.reduce((s, it) => s + itemLineTotalMinor(it), 0))
    setSplitMode('EVEN')
    setGroupSize(1)
    setSaveMode('MY_SHARE_ONLY')
    setShowAddItem(false)
    setNewItemName('')
    setNewItemPrice('')
    setNoteOverride(parsed.merchantName || '')
    setSelectedAccountId(parsed.suggestedAccountId ?? accounts[0]?.id ?? '')
    setSelectedCategoryId(parsed.suggestedCategoryId ?? expenseCategories[0]?.id ?? '')
    if (parsed.totalAmountMinor !== null && parsed.totalAmountMinor > 0) {
      const spec = getCurrencySpec(parsed.currencyCode)
      const major = parsed.totalAmountMinor / spec.minorFactor
      setManualBillInput(spec.minorFactor > 1 ? major.toFixed(2) : String(Math.round(major)))
    } else {
      setManualBillInput('')
    }
  }

  const handleFileSelected = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0]
    e.target.value = ''
    if (!file) return

    setErrorMsg(null)
    setInfoMsg(null)
    setResult(null)
    setEditableItems([])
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
            `Đã đọc ${lines.length} dòng nhưng chưa rõ tổng tiền. Bạn có thể tự nhập tổng bill ngay bên dưới hoặc đổi gói ngôn ngữ rồi quét lại.`,
            `Read ${lines.length} lines but couldn't detect the total. Enter the total below or switch language pack.`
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
    if (!result || editableItems.length === 0) return
    const asParsed = editableItems.map((it) => ({
      name: it.name,
      originalName: it.originalName,
      unitPriceMinor: it.unitPriceMinor,
      quantity: it.quantity,
    }))
    const { items: translated, translatedCount } = translateItemsWithOfflineGlossary(asParsed, language)
    setEditableItems((prev) =>
      prev.map((old, idx) => ({
        ...old,
        name: translated[idx]?.name ?? old.name,
        originalName: translated[idx]?.originalName ?? old.originalName,
      }))
    )
    setInfoMsg(
      translatedCount > 0
        ? tr(
            `Đã dịch nhanh offline ${translatedCount}/${editableItems.length} món siêu thị phổ biến (0đ, 100% trên máy)!`,
            `Translated ${translatedCount}/${editableItems.length} common grocery items offline (100% on-device)!`
          )
        : tr(
            'Các món này chưa có trong từ điển siêu thị nhanh hoặc đã ở ngôn ngữ hiện tại.',
            'Items are already in your language or not in the quick offline grocery glossary.'
          )
    )
  }

  const handleAddCustomItem = () => {
    if (!result) return
    const cleanName = newItemName.trim()
    const cleanedPrice = newItemPrice.replace(/\s+/g, '').replace(',', '.')
    const num = Number(cleanedPrice)
    if (!cleanName || !Number.isFinite(num) || num <= 0) return
    const spec = getCurrencySpec(result.currencyCode)
    const unitMinor = Math.round(num * spec.minorFactor)
    if (unitMinor <= 0) return
    setEditableItems((prev) => [
      ...prev,
      {
        id: `custom_${customItemSeq.current++}`,
        name: cleanName,
        unitPriceMinor: unitMinor,
        quantity: 1,
        included: true,
        sharedBy: 1,
      },
    ])
    setNewItemName('')
    setNewItemPrice('')
    setShowAddItem(false)
  }

  // Compute manual fallback total only when there are 0 items
  const manualTotalMinor = (() => {
    if (!result) return null
    const cleaned = manualBillInput.replace(/\s+/g, '').replace(',', '.')
    const num = Number(cleaned)
    if (!Number.isFinite(num) || num <= 0) return result.totalAmountMinor
    const spec = getCurrencySpec(result.currencyCode)
    return Math.round(num * spec.minorFactor)
  })()

  const summary = result
    ? calculateReceiptSplit({
        items: editableItems,
        baseBillTotalMinor: editableItems.length === 0 ? manualTotalMinor : result.totalAmountMinor,
        initialItemsSumMinor,
        mode: splitMode,
        groupSize,
        saveMode,
        currencyCode: result.currencyCode,
        language,
      })
    : null

  const handleSave = () => {
    if (!result || !summary || summary.finalSaveAmountMinor <= 0) return
    const targetAcc = accounts.find((a) => a.id === selectedAccountId) ?? accounts[0]
    if (!targetAcc) return

    const sameCurrency = result.currencyCode.toUpperCase() === targetAcc.currencyCode.toUpperCase()
    const amountInWallet = sameCurrency
      ? summary.finalSaveAmountMinor
      : convertMinorAmount(summary.finalSaveAmountMinor, result.currencyCode, targetAcc.currencyCode, exchangeRatesToVnd)

    const parsedMillis = result.transactionDate
      ? Date.parse(`${result.transactionDate}T12:00:00`) || Date.now()
      : Date.now()

    const baseNote = noteOverride.trim() || result.merchantName || tr('Hóa đơn đã quét', 'Scanned receipt')
    const finalNote = summary.generatedNote ? `${baseNote} · ${summary.generatedNote}` : baseNote

    const splitItems = buildSplitTransactionItems({
      items: editableItems,
      summary,
      mode: splitMode,
      saveMode,
      groupSize,
    })

    saveTransaction({
      type: 'EXPENSE',
      amount: amountInWallet,
      currencyCode: targetAcc.currencyCode,
      accountId: targetAcc.id,
      categoryId: selectedCategoryId || null,
      merchantName: result.merchantName,
      note: finalNote,
      transactionTimeMillis: parsedMillis,
      source: 'OCR',
      items: splitItems.map((it) => {
        const amtInWallet = sameCurrency
          ? it.amountMinor
          : convertMinorAmount(it.amountMinor, result.currencyCode, targetAcc.currencyCode, exchangeRatesToVnd)
        return {
          itemName: it.name,
          quantity: 1,
          unitPrice: amtInWallet,
          lineTotal: amtInWallet,
        }
      }),
    })
    setResult(null)
    setEditableItems([])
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

  const saveCtaLabel = (() => {
    if (!result || !summary || summary.finalSaveAmountMinor <= 0) {
      return tr('Lưu giao dịch hóa đơn', 'Save receipt transaction')
    }
    const amt = formatMoney(summary.finalSaveAmountMinor, result.currencyCode)
    if (summary.isSplitActive && saveMode === 'MY_SHARE_ONLY') {
      return tr(`Lưu phần tôi · ${amt}`, `Save my share · ${amt}`)
    }
    if (summary.isSplitActive && saveMode === 'I_PAID_FULL_BILL') {
      return tr(`Lưu trả hộ cả bill · ${amt}`, `Save full bill · ${amt}`)
    }
    return tr(`Lưu giao dịch · ${amt}`, `Save transaction · ${amt}`)
  })()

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
                {tr('Quét & Chia hóa đơn', 'Scan & Split receipt')}
              </h2>
              <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-[var(--accent-soft)] text-[var(--forest-deep)] text-xs font-bold">
                <ShieldCheck size={12} />
                {tr('Trên máy · 0đ', 'On-device · Free')}
              </span>
            </div>
            <p className="pb-sm text-[var(--ink-muted)] mt-0.5">
              {tr(
                'Đọc bill trên trình duyệt, sửa SL, chia đều hoặc chọn từng món · Ảnh không gửi lên server',
                'Browser OCR, edit quantities & split bills evenly or by item · 100% private'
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
              {tr('Hoặc thử nhanh hóa đơn mẫu (thử sửa SL & chia bill):', 'Or preview a sample receipt (try editing & splitting):')}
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

          {result && summary && (
            <div className="space-y-4">
              {/* Extracted Total & Split Breakdown Hero */}
              <div className="p-4 rounded-xl bg-[var(--forest-deep)] text-white space-y-2.5">
                <div className="flex items-center justify-between gap-2 pb-sm text-white/75">
                  <span>
                    {langDisplay ? tr(`Nhận diện: ${langDisplay}`, `Detected: ${langDisplay}`) : result.currencyCode}
                  </span>
                  {result.transactionDate && <span className="tnum">{result.transactionDate}</span>}
                </div>
                <div className="flex items-baseline justify-between gap-3">
                  <div>
                    <div className="text-xs text-white/70">
                      {summary.isSplitActive ? tr('Tổng cả hóa đơn', 'Full receipt total') : tr('Tổng hóa đơn', 'Receipt total')}
                    </div>
                    <div className="pb-display-amount">
                      {summary.billTotalMinor > 0
                        ? formatMoney(summary.billTotalMinor, result.currencyCode)
                        : tr('Chưa rõ tổng tiền', 'Total not found')}
                    </div>
                  </div>
                  {result.merchantName && (
                    <div className="pb-sm font-semibold text-white/90 text-right truncate max-w-[50%]">
                      {result.merchantName}
                    </div>
                  )}
                </div>

                {summary.isSplitActive && (
                  <div className="grid grid-cols-2 gap-2 pt-2 border-t border-white/15">
                    <div className="px-3 py-2 rounded-lg bg-white/12">
                      <div className="text-xs text-white/75">{tr('Phần của tôi', 'My share')}</div>
                      <div className="text-base font-extrabold tnum text-white">
                        {formatMoney(summary.myShareMinor, result.currencyCode)}
                      </div>
                    </div>
                    <div className="px-3 py-2 rounded-lg bg-amber-400/20">
                      <div className="text-xs text-amber-100">{tr('Nhóm nợ / Khác', "Others' share")}</div>
                      <div className="text-base font-extrabold tnum text-amber-100">
                        {formatMoney(summary.othersOweMinor, result.currencyCode)}
                      </div>
                    </div>
                  </div>
                )}

                {result.totalMethod === 'SMART_MAX_AMOUNT' && (
                  <div className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg bg-amber-400/20 text-amber-100 text-xs font-medium">
                    <TriangleAlert size={13} />
                    {tr(
                      'Ước tính từ số lớn nhất hợp lệ (đã lọc tiền khách đưa/tiền thừa) — hãy kiểm tra lại',
                      'Estimated from largest valid amount (cash tendered/change excluded) — please verify'
                    )}
                  </div>
                )}
              </div>

              {/* Group Bill Splitting Control Panel */}
              {summary.billTotalMinor > 0 && (
                <div className="p-3.5 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] space-y-3">
                  <div className="flex items-center justify-between gap-2">
                    <div className="inline-flex items-center gap-1.5 pb-sm font-bold text-[var(--ink-primary)]">
                      <Users size={15} className="text-[var(--forest-deep)]" />
                      {tr('Chia bill nhóm', 'Split bill')}
                    </div>
                    <div className="inline-flex p-0.5 rounded-lg bg-[var(--bg-subtle)]">
                      <button
                        type="button"
                        onClick={() => setSplitMode('EVEN')}
                        className={`px-2.5 py-1 rounded-md text-xs font-bold transition-colors ${
                          splitMode === 'EVEN'
                            ? 'bg-[var(--forest-deep)] text-white'
                            : 'text-[var(--ink-muted)] hover:text-[var(--ink-primary)]'
                        }`}
                      >
                        {tr('Chia đều', 'Split even')}
                      </button>
                      {editableItems.length > 0 && (
                        <button
                          type="button"
                          onClick={() => {
                            setSplitMode('ITEMIZED')
                            if (groupSize < 2) setGroupSize(2)
                          }}
                          className={`px-2.5 py-1 rounded-md text-xs font-bold transition-colors ${
                            splitMode === 'ITEMIZED'
                              ? 'bg-[var(--forest-deep)] text-white'
                              : 'text-[var(--ink-muted)] hover:text-[var(--ink-primary)]'
                          }`}
                        >
                          {tr('Từng món', 'By item')}
                        </button>
                      )}
                    </div>
                  </div>

                  {splitMode === 'EVEN' ? (
                    <div className="flex items-center justify-between gap-2 flex-wrap">
                      <div className="flex items-center gap-1.5">
                        {[1, 2, 3, 4].map((n) => (
                          <button
                            key={n}
                            type="button"
                            onClick={() => setGroupSize(n)}
                            className={`px-2.5 py-1 rounded-lg border text-xs font-bold transition-colors ${
                              groupSize === n
                                ? 'bg-[var(--accent-soft)] border-[var(--forest-deep)] text-[var(--forest-deep)]'
                                : 'bg-[var(--bg-surface)] border-[var(--border-hairline)] text-[var(--ink-primary)]'
                            }`}
                          >
                            {n === 1 ? tr('1 mình', 'Solo') : `${n}p`}
                          </button>
                        ))}
                      </div>
                      <div className="inline-flex items-center gap-2">
                        <button
                          type="button"
                          disabled={groupSize <= 1}
                          onClick={() => setGroupSize((g) => clampGroup(g - 1))}
                          className="w-7 h-7 rounded-full border border-[var(--border-hairline)] bg-[var(--bg-surface)] inline-flex items-center justify-center text-[var(--forest-deep)] disabled:opacity-40"
                          aria-label={tr('Giảm số người', 'Decrease people')}
                        >
                          <Minus size={14} />
                        </button>
                        <span className="min-w-6 text-center text-sm font-extrabold tnum text-[var(--forest-deep)]">
                          {groupSize}
                        </span>
                        <button
                          type="button"
                          disabled={groupSize >= 20}
                          onClick={() => setGroupSize((g) => clampGroup(g + 1))}
                          className="w-7 h-7 rounded-full border border-[var(--border-hairline)] bg-[var(--bg-surface)] inline-flex items-center justify-center text-[var(--forest-deep)] disabled:opacity-40"
                          aria-label={tr('Tăng số người', 'Increase people')}
                        >
                          <Plus size={14} />
                        </button>
                      </div>
                    </div>
                  ) : (
                    <div className="space-y-1.5">
                      <div className="flex items-center justify-between gap-2 flex-wrap">
                        <span className="text-xs text-[var(--ink-muted)]">{tr('Đặt nhanh:', 'Quick set:')}</span>
                        <div className="flex items-center gap-1.5">
                          {[1, 2, 3].map((div) => (
                            <button
                              key={div}
                              type="button"
                              onClick={() => {
                                if (div > 1) setGroupSize(div)
                                setEditableItems((prev) =>
                                  prev.map((it) => ({ ...it, included: true, sharedBy: div }))
                                )
                              }}
                              className="px-2.5 py-1 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-surface)] text-xs font-semibold text-[var(--ink-primary)] hover:bg-[var(--accent-soft)]"
                            >
                              {div === 1 ? tr('Tất cả ÷1', 'All ÷1') : tr(`Chia ${div}`, `All ÷${div}`)}
                            </button>
                          ))}
                        </div>
                      </div>
                      <p className="text-xs text-[var(--ink-muted)]">
                        {tr(
                          'Bỏ tích món của người khác hoặc bấm ÷1/÷2/÷3 trên từng món ăn chung bên dưới.',
                          "Untick others' items or tap ÷1/÷2/÷3 on shared items below."
                        )}
                      </p>
                    </div>
                  )}

                  {summary.isSplitActive && (
                    <div className="pt-2.5 border-t border-[var(--border-hairline)] space-y-2">
                      <div className="text-xs font-semibold text-[var(--ink-muted)]">
                        {tr('Ghi số tiền nào vào ví:', 'Amount to record in wallet:')}
                      </div>
                      <div className="grid grid-cols-2 gap-2">
                        <button
                          type="button"
                          onClick={() => setSaveMode('MY_SHARE_ONLY')}
                          className={`text-left px-3 py-2 rounded-xl border transition-colors ${
                            saveMode === 'MY_SHARE_ONLY'
                              ? 'bg-[var(--accent-soft)] border-[var(--forest-deep)]'
                              : 'bg-[var(--bg-surface)] border-[var(--border-hairline)]'
                          }`}
                        >
                          <div className="text-xs font-semibold text-[var(--forest-deep)]">
                            {tr('Phần của tôi', 'My share only')}
                          </div>
                          <div className="text-sm font-extrabold tnum text-[var(--ink-primary)]">
                            {formatMoney(summary.myShareMinor, result.currencyCode)}
                          </div>
                        </button>
                        <button
                          type="button"
                          onClick={() => setSaveMode('I_PAID_FULL_BILL')}
                          className={`text-left px-3 py-2 rounded-xl border transition-colors ${
                            saveMode === 'I_PAID_FULL_BILL'
                              ? 'bg-[var(--accent-soft)] border-[var(--forest-deep)]'
                              : 'bg-[var(--bg-surface)] border-[var(--border-hairline)]'
                          }`}
                        >
                          <div className="text-xs font-semibold text-[var(--forest-deep)]">
                            {tr('Tôi trả hộ cả bill', 'I paid full bill')}
                          </div>
                          <div className="text-sm font-extrabold tnum text-[var(--ink-primary)]">
                            {formatMoney(summary.billTotalMinor, result.currencyCode)}
                          </div>
                        </button>
                      </div>
                      {summary.generatedNote && (
                        <p className="text-xs font-medium text-[var(--forest-deep)]">
                          {tr(`Ghi chú tự động: ${summary.generatedNote}`, `Auto note: ${summary.generatedNote}`)}
                        </p>
                      )}
                    </div>
                  )}
                </div>
              )}

              {/* Editable Merchant, Manual Bill Total (when 0 items), Wallet & Category */}
              <div className="space-y-3">
                <div className={editableItems.length === 0 ? 'grid grid-cols-1 sm:grid-cols-2 gap-3' : ''}>
                  {editableItems.length === 0 && (
                    <div>
                      <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1">
                        {tr(`Tổng bill (${result.currencyCode})`, `Bill total (${result.currencyCode})`)}
                      </label>
                      <input
                        type="text"
                        inputMode="decimal"
                        value={manualBillInput}
                        onChange={(e) => setManualBillInput(e.target.value)}
                        placeholder="0"
                        className="w-full px-3.5 py-2 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body font-bold tnum text-[var(--ink-primary)]"
                      />
                    </div>
                  )}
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

              {/* Editable Line Items + Quantity Controls + Per-Item Split + Offline Glossary Translate */}
              <div>
                <div className="flex items-center justify-between gap-2 mb-2 flex-wrap">
                  <div className="pb-sm font-bold text-[var(--ink-primary)]">
                    {tr(`Danh sách món (${editableItems.length})`, `Items (${editableItems.length})`)}
                  </div>
                  <div className="flex items-center gap-1.5">
                    {editableItems.length > 0 && (
                      <button
                        type="button"
                        onClick={handleTranslateOfflineGlossary}
                        className="pb-interactive inline-flex items-center gap-1 px-2.5 py-1 rounded-full bg-[var(--accent-soft)] text-[var(--forest-deep)] text-xs font-semibold"
                      >
                        <Languages size={13} />
                        {tr('Dịch nhanh', 'Translate')}
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => setShowAddItem((v) => !v)}
                      className="pb-interactive inline-flex items-center gap-1 px-2.5 py-1 rounded-full bg-[var(--bg-subtle)] text-[var(--ink-primary)] text-xs font-semibold"
                    >
                      <Plus size={13} />
                      {tr('Thêm món', 'Add item')}
                    </button>
                  </div>
                </div>

                {showAddItem && (
                  <div className="mb-2.5 flex items-center gap-2">
                    <input
                      type="text"
                      value={newItemName}
                      onChange={(e) => setNewItemName(e.target.value)}
                      placeholder={tr('Tên món...', 'Item name...')}
                      className="flex-1 min-w-0 px-3 py-2 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] text-sm"
                    />
                    <input
                      type="text"
                      inputMode="decimal"
                      value={newItemPrice}
                      onChange={(e) => setNewItemPrice(e.target.value)}
                      placeholder={result.currencyCode}
                      className="w-24 px-3 py-2 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] text-sm tnum"
                    />
                    <button
                      type="button"
                      onClick={handleAddCustomItem}
                      className="p-2 rounded-xl bg-[var(--forest-deep)] text-white shrink-0"
                      aria-label={tr('Xác nhận thêm món', 'Confirm add item')}
                    >
                      <Check size={16} />
                    </button>
                  </div>
                )}

                {editableItems.length > 0 && (
                  <div className="space-y-2">
                    {editableItems.map((item) => {
                      const isItemized = splitMode === 'ITEMIZED'
                      const lineTotal = itemLineTotalMinor(item)
                      const myShare = itemMyShareMinor(item)
                      const maxCycle = Math.min(10, Math.max(4, groupSize))
                      return (
                        <div
                          key={item.id}
                          className={`p-3 rounded-xl border border-[var(--border-hairline)] bg-[var(--bg-canvas)] space-y-2 transition-opacity ${
                            isItemized && !item.included ? 'opacity-50' : 'opacity-100'
                          }`}
                        >
                          <div className="flex items-start justify-between gap-2.5">
                            <div className="flex items-start gap-2.5 min-w-0 flex-1">
                              {isItemized && (
                                <button
                                  type="button"
                                  onClick={() =>
                                    setEditableItems((prev) =>
                                      prev.map((it) =>
                                        it.id === item.id ? { ...it, included: !it.included } : it
                                      )
                                    )
                                  }
                                  className={`mt-0.5 w-5 h-5 rounded-full border inline-flex items-center justify-center shrink-0 ${
                                    item.included
                                      ? 'bg-[var(--forest-deep)] border-[var(--forest-deep)] text-white'
                                      : 'bg-[var(--bg-surface)] border-[var(--border-hairline)]'
                                  }`}
                                  aria-label={tr('Chọn món này', 'Toggle item')}
                                >
                                  {item.included && <Check size={12} />}
                                </button>
                              )}
                              <div className="min-w-0 flex-1">
                                <div
                                  className={`pb-sm font-semibold text-[var(--ink-primary)] truncate ${
                                    isItemized && !item.included ? 'line-through' : ''
                                  }`}
                                >
                                  {item.name}
                                </div>
                                {item.originalName && item.originalName !== item.name && (
                                  <div className="text-xs text-[var(--ink-muted)] truncate">{item.originalName}</div>
                                )}
                              </div>
                            </div>
                            <div className="text-right shrink-0">
                              <div
                                className={`tnum pb-sm font-bold ${
                                  isItemized && item.included && item.sharedBy > 1
                                    ? 'text-[var(--forest-deep)]'
                                    : 'text-[var(--ink-primary)]'
                                }`}
                              >
                                {formatMoney(
                                  isItemized && item.included && item.sharedBy > 1 ? myShare : lineTotal,
                                  result.currencyCode
                                )}
                              </div>
                              {isItemized && item.included && item.sharedBy > 1 && (
                                <div className="text-[11px] tnum text-[var(--ink-muted)]">
                                  / {formatMoney(lineTotal, result.currencyCode)}
                                </div>
                              )}
                            </div>
                          </div>

                          <div className="flex items-center justify-between gap-2">
                            <div className="inline-flex items-center gap-1.5">
                              <button
                                type="button"
                                disabled={item.quantity <= 1}
                                onClick={() =>
                                  setEditableItems((prev) =>
                                    prev.map((it) =>
                                      it.id === item.id ? { ...it, quantity: clampQuantity(it.quantity - 1) } : it
                                    )
                                  )
                                }
                                className="w-6 h-6 rounded-full border border-[var(--border-hairline)] bg-[var(--bg-surface)] inline-flex items-center justify-center text-[var(--forest-deep)] disabled:opacity-35"
                                aria-label={tr('Giảm số lượng', 'Decrease quantity')}
                              >
                                <Minus size={12} />
                              </button>
                              <span className="min-w-7 text-center text-xs font-bold tnum text-[var(--ink-primary)]">
                                ×{item.quantity}
                              </span>
                              <button
                                type="button"
                                disabled={item.quantity >= 99}
                                onClick={() =>
                                  setEditableItems((prev) =>
                                    prev.map((it) =>
                                      it.id === item.id ? { ...it, quantity: clampQuantity(it.quantity + 1) } : it
                                    )
                                  )
                                }
                                className="w-6 h-6 rounded-full border border-[var(--border-hairline)] bg-[var(--bg-surface)] inline-flex items-center justify-center text-[var(--forest-deep)] disabled:opacity-35"
                                aria-label={tr('Tăng số lượng', 'Increase quantity')}
                              >
                                <Plus size={12} />
                              </button>
                              {item.quantity > 1 && (
                                <span className="text-[11px] text-[var(--ink-muted)] tnum">
                                  @ {formatMoney(item.unitPriceMinor, result.currencyCode)}
                                </span>
                              )}
                            </div>

                            <div className="inline-flex items-center gap-2">
                              {isItemized && item.included && (
                                <button
                                  type="button"
                                  onClick={() =>
                                    setEditableItems((prev) =>
                                      prev.map((it) =>
                                        it.id === item.id
                                          ? { ...it, sharedBy: it.sharedBy >= maxCycle ? 1 : it.sharedBy + 1 }
                                          : it
                                      )
                                    )
                                  }
                                  className={`px-2 py-0.5 rounded-lg border text-xs font-bold transition-colors ${
                                    item.sharedBy > 1
                                      ? 'bg-[var(--accent-soft)] border-[var(--forest-deep)] text-[var(--forest-deep)]'
                                      : 'bg-[var(--bg-surface)] border-[var(--border-hairline)] text-[var(--ink-muted)]'
                                  }`}
                                >
                                  {item.sharedBy === 1
                                    ? tr('Của tôi (÷1)', 'Mine (÷1)')
                                    : tr(`Chia ${item.sharedBy}`, `÷${item.sharedBy}`)}
                                </button>
                              )}
                              <button
                                type="button"
                                onClick={() =>
                                  setEditableItems((prev) => prev.filter((it) => it.id !== item.id))
                                }
                                className="p-1 text-[var(--ink-muted)] hover:text-red-700"
                                aria-label={tr('Xóa món', 'Remove item')}
                              >
                                <Trash2 size={14} />
                              </button>
                            </div>
                          </div>
                        </div>
                      )
                    })}
                  </div>
                )}
              </div>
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
            disabled={!summary || summary.finalSaveAmountMinor <= 0 || isScanning}
            onClick={handleSave}
            className="pb-interactive flex-1 py-3 rounded-xl bg-[var(--forest-deep)] text-white pb-body font-semibold hover:bg-[var(--forest-mid)] disabled:opacity-45"
          >
            {saveCtaLabel}
          </button>
        </div>
      </div>
    </div>
  )
}
