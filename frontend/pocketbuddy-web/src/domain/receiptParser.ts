import { normalizeVietnamese } from './currency'
import type { Account, AppLanguage, Category } from './types'

export interface OcrTextLine {
  text: string
  left: number
  top: number
  right: number
  bottom: number
}

export type TotalDetectionMethod =
  | 'KEYWORD_MATCH'
  | 'ITEM_SUM'
  | 'SMART_MAX_AMOUNT'
  | 'NONE'

export interface ParsedReceiptItem {
  name: string
  originalName?: string
  unitPriceMinor: number
  quantity: number
}

export interface ReceiptParseResult {
  merchantName: string | null
  currencyCode: string
  totalAmountMinor: number | null
  transactionDate: string | null // YYYY-MM-DD
  items: ParsedReceiptItem[]
  suggestedCategoryId: string | null
  suggestedAccountId: string | null
  rawLineCount: number
  totalMethod: TotalDetectionMethod
  detectedLanguage: string | null
}

interface OcrRow {
  lines: OcrTextLine[]
  avgCenterY: number
  maxHeight: number
  fullText: string
}

interface ExtractedPrice {
  amountMinor: number
  start: number
  end: number
}

const DATE_DMY_REGEX = /(?<![0-9])(\d{1,2})[/.\-](\d{1,2})[/.\-](\d{2,4})(?![0-9])/
const DATE_YMD_REGEX = /(?<![0-9])(20\d{2})[/.\-](\d{1,2})[/.\-](\d{1,2})(?![0-9])/
const TIME_REGEX = /(?<![0-9])\d{1,2}:\d{2}(?::\d{2})?(?![0-9])/
const LONG_CODE_REGEX = /(?<![0-9])\d{8,}(?![0-9])/

const DECIMAL_PRICE_REGEX =
  /(?<![0-9])(?:[€$£]\s*)?(\d{1,5})[.,](\d{2})(?:\s*(?:€|eur|\$|usd|£|gbp))?(?![0-9])/gi
const VND_GROUPED_PRICE_REGEX =
  /(?<![0-9])(\d{1,3}(?:[.,]\d{3})+)(?:\s*(?:đ|d|vnd|vnđ))?(?![0-9])/gi
const VND_SUFFIXED_PLAIN_REGEX =
  /(?<![0-9])(\d{4,9})\s*(?:đ|vnd|vnđ)(?![a-z0-9])/gi
const JPY_PRICE_REGEX =
  /(?<![0-9])(?:¥\s*)?(\d{1,3}(?:,\d{3})+|\d{2,7})(?:\s*(?:¥|jpy))?(?![0-9])/gi

const STRONG_TOTAL_PHRASES = [
  'tong cong', 'tong thanh toan', 'thanh toan', 'phai tra', 'tong tien',
  'cong tien hang', 'tong hoa don',
  'total ttc', 'net a payer', 'total a payer', 'montant total', 'montant a payer', 'a payer',
  'totale complessivo', 'totale euro', 'totale eur', 'importo pagato',
  'importo totale', 'totale dovuto', 'totale da pagare',
  'gesamtbetrag', 'zu zahlen', 'endbetrag', 'rechnungsbetrag', 'summe eur',
  'importe total', 'total a pagar', 'total pagar',
  'grand total', 'amount due', 'balance due', 'total due', 'amount paid',
]

const STRONG_TOTAL_WORDS = ['total', 'totale', 'gesamt', 'summe']

const EXCLUDED_TOTAL_PHRASES = [
  'subtotal', 'sub total', 'sub-total', 'sous-total', 'sous total',
  'subtotale', 'sub-totale', 'zwischensumme', 'imponibile',
  'tam tinh', 'tong sl', 'tong so luong', 'total qty', 'total items', 'so luong',
  'totale iva', 'totale sconto', 'totale punti', 'totale articoli', 'totale pezzi',
  'total tva', 'totale contanti',
  'tien khach', 'khach dua', 'tien thua', 'tra lai', 'thoi lai',
  'a rendre', 'monnaie rendue',
]

const EXCLUDED_TOTAL_WORDS = [
  'contanti', 'contante', 'resto', 'especes', 'rendu',
  'gegeben', 'ruckgeld', 'efectivo', 'cambio', 'change', 'tendered', 'netto',
]

const SMART_MAX_EXCLUDED_PHRASES = [
  'tien khach', 'khach dua', 'tien mat', 'tien thua', 'tra lai', 'thoi lai',
  'subtotal', 'sub total', 'sub-total', 'sous-total', 'sous total',
  'subtotale', 'sub-totale', 'zwischensumme', 'imponibile',
  'giam gia', 'chiet khau', 'khuyen mai', 'diem tich', 'tich diem',
  'ma so thue', 'partita iva', 'p.iva', 'codice fiscale', 'c.f.',
  'documento commerciale', 'a rendre', 'sans contact', 'kartenzahlung', 'barzahlung',
  'so dien thoai', 'dien thoai', 'hotline', 'so hd', 'ma gd', 'so phieu',
]

const SMART_MAX_EXCLUDED_WORDS = [
  'contanti', 'contante', 'resto', 'especes', 'rendu', 'monnaie',
  'gegeben', 'ruckgeld', 'efectivo', 'cambio', 'change', 'cash', 'tendered',
  'iva', 'tva', 'vat', 'tax', 'thue', 'gtgt', 'mwst', 'ust',
  'sconto', 'discount', 'remise', 'rabatt', 'descuento', 'voucher', 'saving', 'points',
  'mst', 'siret', 'cif', 'nif', 'tel', 'sdt', 'fax', 'netto',
]

const NON_ITEM_PHRASES = [
  'tong cong', 'tong tien', 'tong thanh toan', 'thanh toan', 'phai tra', 'tam tinh',
  'subtotal', 'sub-total', 'sous-total', 'subtotale', 'sub-totale', 'zwischensumme',
  'net a payer', 'a payer', 'totale complessivo', 'importo pagato', 'importo totale',
  'gesamtbetrag', 'zu zahlen', 'endbetrag', 'importe total', 'total a pagar',
  'tien khach', 'khach dua', 'tien mat', 'tien thua', 'tra lai', 'thoi lai',
  'sans contact', 'a rendre', 'monnaie rendue', 'carte bancaire',
  'partita iva', 'p.iva', 'codice fiscale', 'documento commerciale', 'pagobancomat',
  'barzahlung', 'ec-karte', 'kartenzahlung', 'ust-id', 'kassenbon', 'vielen dank',
  'giam gia', 'chiet khau', 'khuyen mai', 'discount', 'saving', 'voucher',
  'diem tich', 'tich diem', 'points', 'member',
  'hoa don', 'phieu thanh toan', 'phieu tinh tien', 'receipt', 'invoice', 'scontrino', 'factura',
  'ma so thue', 'siret', 'hotline', 'dien thoai',
  'cam on', 'hen gap lai', 'merci', 'thank you', 'welcome', 'grazie', 'arrivederci', 'gracias', 'vuelva pronto',
  'thu ngan', 'cashier', 'quay', 'so hd', 'operatore',
  'ten hang', 'don gia', 'thanh tien', 'so luong', 'dvt',
]

const NON_ITEM_WORDS = [
  'total', 'totale', 'gesamt', 'summe', 'imponibile', 'netto',
  'contanti', 'contante', 'resto', 'bancomat', 'carta', 'pagamento',
  'especes', 'rendu', 'monnaie', 'cb', 'visa', 'mastercard', 'cash', 'card', 'bank', 'change', 'tendered',
  'gegeben', 'ruckgeld', 'efectivo', 'cambio', 'tarjeta', 'pagado',
  'vat', 'tva', 'iva', 'thue', 'tax', 'gtgt', 'mwst', 'ust', 'aliquota',
  'sconto', 'risparmio', 'omaggio', 'remise', 'reduction', 'rabatt', 'descuento', 'ahorro',
  'mst', 'tel', 'sdt', 'cif', 'nif', 'cassa', 'danke',
  'ngay', 'gio', 'date', 'time', 'sl', 'qty', 'price',
]

const HEADER_SKIP_PHRASES = [
  'hoa don', 'phieu thanh toan', 'phieu tinh tien', 'receipt', 'invoice',
  'documento commerciale', 'scontrino', 'kassenbon', 'factura',
  'ma so thue', 'partita iva', 'p.iva', 'codice fiscale', 'siret',
  'hotline', 'dc:', 'dia chi', 'address', 'thu ngan', 'cashier', 'so hd',
]

const HEADER_SKIP_WORDS = ['mst', 'sdt', 'tel', 'ngay', 'date', 'gio', 'quay', 'cassa', 'cif', 'nif']

// Lightweight built-in European grocery & cafe offline glossary (IT/FR/DE/ES -> VI/EN, 0đ, 0ms)
const GROCERY_GLOSSARY: Array<{ pattern: RegExp; vi: string; en: string }> = [
  // Italian
  { pattern: /\bolio\s+extra\s+vergine.*oliva\b/i, vi: 'Dầu ô-liu nguyên chất', en: 'Extra virgin olive oil' },
  { pattern: /\bolio\s+d'?oliva\b/i, vi: 'Dầu ô-liu', en: 'Olive oil' },
  { pattern: /\bacqua\s+nat(?:urale|\.)?\b/i, vi: 'Nước suối không ga', en: 'Still mineral water' },
  { pattern: /\bacqua\s+friz(?:zante|\.)?\b/i, vi: 'Nước khoáng có ga', en: 'Sparkling water' },
  { pattern: /\bprosciutto\s+crudo\b/i, vi: 'Thịt nguội Prosciutto sống', en: 'Prosciutto crudo ham' },
  { pattern: /\bprosciutto\s+cotto\b/i, vi: 'Giăm bông nấu chín', en: 'Cooked ham' },
  { pattern: /\bpasta\s+barilla\b/i, vi: 'Mì Ý Barilla', en: 'Barilla pasta' },
  { pattern: /\b(?:spaghetti|rigatoni|penne|fusilli|pasta)\b/i, vi: 'Mì Ý', en: 'Italian pasta' },
  { pattern: /\blatte\s+(?:intero|parz|fresco)?\b/i, vi: 'Sữa tươi', en: 'Fresh milk' },
  { pattern: /\bpane\b/i, vi: 'Bánh mì', en: 'Bread' },
  { pattern: /\b(?:parmigiano|mozzarella|formaggio|ricotta)\b/i, vi: 'Phô mai Ý', en: 'Italian cheese' },
  { pattern: /\buova\b/i, vi: 'Trứng gà', en: 'Eggs' },
  { pattern: /\bpollo\b/i, vi: 'Thịt gà', en: 'Chicken' },
  { pattern: /\bpomodor[oi]\b/i, vi: 'Cà chua', en: 'Tomatoes' },
  { pattern: /\bcaffe\s+espresso\b/i, vi: 'Cà phê Espresso', en: 'Espresso coffee' },
  // French
  { pattern: /\bbaguette(?:\s+tradition)?\b/i, vi: 'Bánh mì Baguette', en: 'French baguette' },
  { pattern: /\blait(?:\s+bio)?(?:\s+demi[\s-]ecreme)?\b/i, vi: 'Sữa tươi hữu cơ', en: 'Organic milk' },
  { pattern: /\bavocats?\b/i, vi: 'Quả bơ', en: 'Avocados' },
  { pattern: /\bcafe\s+espresso\b/i, vi: 'Cà phê hạt Espresso', en: 'Espresso coffee beans' },
  { pattern: /\bfromage\b/i, vi: 'Phô mai', en: 'Cheese' },
  { pattern: /\bpoulet\b/i, vi: 'Thịt gà', en: 'Chicken' },
  { pattern: /\boeufs?\b/i, vi: 'Trứng', en: 'Eggs' },
  { pattern: /\bpain\b/i, vi: 'Bánh mì', en: 'Bread' },
  { pattern: /\bbeurre\b/i, vi: 'Bơ lạt', en: 'Butter' },
  { pattern: /\beau\s+minerale\b/i, vi: 'Nước khoáng', en: 'Mineral water' },
  { pattern: /\bcroissant\b/i, vi: 'Bánh sừng bò', en: 'Butter croissant' },
  // German
  { pattern: /\bmilch\b/i, vi: 'Sữa tươi', en: 'Milk' },
  { pattern: /\bbrot(?:chen)?\b/i, vi: 'Bánh mì', en: 'Bread' },
  { pattern: /\b(?:kase|kaese)\b/i, vi: 'Phô mai', en: 'Cheese' },
  { pattern: /\bwasser\b/i, vi: 'Nước suối', en: 'Water' },
  { pattern: /\beier\b/i, vi: 'Trứng', en: 'Eggs' },
  // Spanish
  { pattern: /\bleche\b/i, vi: 'Sữa tươi', en: 'Milk' },
  { pattern: /\bqueso\b/i, vi: 'Phô mai', en: 'Cheese' },
  { pattern: /\bjamon\b/i, vi: 'Thịt nguội Jamón', en: 'Cured ham' },
  { pattern: /\bagua\b/i, vi: 'Nước suối', en: 'Water' },
  { pattern: /\bhuevos\b/i, vi: 'Trứng', en: 'Eggs' },
]

function escapeRegex(word: string): string {
  return word.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

function containsWord(haystack: string, word: string): boolean {
  const rx = new RegExp(`(?<![a-z0-9])${escapeRegex(word)}(?![a-z0-9])`)
  return rx.test(haystack)
}

function groupIntoRows(lines: OcrTextLine[], medianHeight: number): OcrRow[] {
  const yTolerance = Math.max(8, medianHeight * 0.65)
  const sortedByY = [...lines].sort((a, b) => (a.top + a.bottom) / 2 - (b.top + b.bottom) / 2)
  const buckets: OcrTextLine[][] = []

  for (const line of sortedByY) {
    const centerY = (line.top + line.bottom) / 2
    const last = buckets[buckets.length - 1]
    if (last) {
      const avgY = last.reduce((sum, l) => sum + (l.top + l.bottom) / 2, 0) / last.length
      if (Math.abs(centerY - avgY) <= yTolerance) {
        last.push(line)
        continue
      }
    }
    buckets.push([line])
  }

  return buckets.map((bucket) => {
    const ordered = [...bucket].sort((a, b) => a.left - b.left)
    const avgCenterY = ordered.reduce((sum, l) => sum + (l.top + l.bottom) / 2, 0) / ordered.length
    const maxHeight = Math.max(...ordered.map((l) => Math.max(1, l.bottom - l.top)))
    const fullText = ordered
      .map((l) => l.text.trim())
      .join(' ')
      .replace(/\s+/g, ' ')
      .trim()
    return { lines: ordered, avgCenterY, maxHeight, fullText }
  })
}

function detectCurrency(allText: string, defaultCurrency: string): string {
  const norm = normalizeVietnamese(allText)
  if (
    allText.includes('€') ||
    containsWord(norm, 'eur') ||
    containsWord(norm, 'euro') ||
    containsWord(norm, 'ttc') ||
    containsWord(norm, 'tva') ||
    containsWord(norm, 'iva') ||
    containsWord(norm, 'mwst') ||
    norm.includes('totale complessivo') ||
    norm.includes('scontrino') ||
    norm.includes('kassenbon') ||
    norm.includes('importe total')
  ) {
    return 'EUR'
  }
  if (allText.includes('£') || containsWord(norm, 'gbp')) return 'GBP'
  if (allText.includes('¥') || containsWord(norm, 'jpy')) return 'JPY'
  if (allText.includes('$') || containsWord(norm, 'usd')) return 'USD'
  if (
    /[đĐ]/.test(allText) ||
    containsWord(norm, 'vnd') ||
    norm.includes('tong cong') ||
    norm.includes('thanh toan') ||
    new RegExp(VND_GROUPED_PRICE_REGEX.source, 'i').test(allText)
  ) {
    return 'VND'
  }
  return defaultCurrency.toUpperCase()
}

function detectLanguageHint(allText: string): string | null {
  const norm = normalizeVietnamese(allText)
  if (
    norm.includes('totale complessivo') ||
    norm.includes('documento commerciale') ||
    norm.includes('p.iva') ||
    containsWord(norm, 'contanti') ||
    containsWord(norm, 'grazie') ||
    norm.includes('esselunga')
  ) {
    return 'it'
  }
  if (
    norm.includes('total ttc') ||
    norm.includes('sans contact') ||
    norm.includes('merci') ||
    containsWord(norm, 'tva') ||
    norm.includes('carrefour')
  ) {
    return 'fr'
  }
  if (containsWord(norm, 'mwst') || norm.includes('zu zahlen') || norm.includes('kassenbon') || containsWord(norm, 'gesamt')) {
    return 'de'
  }
  if (norm.includes('importe total') || containsWord(norm, 'efectivo') || containsWord(norm, 'gracias')) {
    return 'es'
  }
  if (/[ăâđêôơưàáạảãèéẹẻẽìíịỉĩòóọỏõùúụủũỳýỵỷỹ]/i.test(allText) || norm.includes('tong cong') || norm.includes('thanh toan')) {
    return 'vi'
  }
  return 'en'
}

function extractMerchant(rows: OcrRow[]): string | null {
  for (const row of rows.slice(0, 5)) {
    const text = row.fullText.trim()
    if (text.length < 3 || text.length > 48) continue
    const norm = normalizeVietnamese(text)
    if (HEADER_SKIP_PHRASES.some((p) => norm.includes(p))) continue
    if (HEADER_SKIP_WORDS.some((w) => containsWord(norm, w))) continue
    const letters = (text.match(/\p{L}/gu) ?? []).length
    const nonSpace = text.replace(/\s/g, '').length
    if (letters < 3 || letters * 2 < nonSpace) continue
    if (
      norm.startsWith('so ') ||
      norm.includes('phuong ') ||
      norm.includes('quan ') ||
      norm.includes('rue ') ||
      norm.includes('avenue ') ||
      norm.includes('boulevard ') ||
      norm.startsWith('via ') ||
      norm.includes('piazza ') ||
      norm.includes('corso ') ||
      norm.includes('str.') ||
      norm.includes('strasse ') ||
      norm.startsWith('calle ')
    ) {
      continue
    }
    return prettifyMerchant(text)
  }
  return null
}

function prettifyMerchant(raw: string): string {
  const cleaned = raw.replace(/[=*#_~]{2,}/g, '').trim()
  const letters = cleaned.match(/\p{L}/gu) ?? []
  const isAllUpper = letters.length > 0 && letters.every((ch) => ch === ch.toUpperCase())
  if (!isAllUpper) return cleaned
  return cleaned
    .split(' ')
    .map((word) => {
      if (word.length <= 2 && word === word.toUpperCase()) return word
      return word.charAt(0).toUpperCase() + word.slice(1).toLowerCase()
    })
    .join(' ')
}

function extractDate(rows: OcrRow[]): string | null {
  for (const row of rows) {
    const ymd = DATE_YMD_REGEX.exec(row.fullText)
    if (ymd) {
      const y = Number(ymd[1])
      const mo = Number(ymd[2])
      const d = Number(ymd[3])
      if (y >= 2015 && y <= 2035 && mo >= 1 && mo <= 12 && d >= 1 && d <= 31) {
        return `${y}-${String(mo).padStart(2, '0')}-${String(d).padStart(2, '0')}`
      }
    }
    const dmy = DATE_DMY_REGEX.exec(row.fullText)
    if (dmy) {
      const d = Number(dmy[1])
      const mo = Number(dmy[2])
      const yRaw = Number(dmy[3])
      const y = yRaw < 100 ? 2000 + yRaw : yRaw
      if (y >= 2015 && y <= 2035 && mo >= 1 && mo <= 12 && d >= 1 && d <= 31) {
        return `${y}-${String(mo).padStart(2, '0')}-${String(d).padStart(2, '0')}`
      }
    }
  }
  return null
}

function extractPrices(text: string, currencyCode: string): ExtractedPrice[] {
  const results: ExtractedPrice[] = []
  const code = currencyCode.toUpperCase()

  if (code === 'VND') {
    for (const m of text.matchAll(VND_GROUPED_PRICE_REGEX)) {
      const digits = m[1].replace(/[.,]/g, '')
      const val = Number(digits)
      if (Number.isFinite(val) && val >= 1_000 && val <= 500_000_000 && m.index !== undefined) {
        results.push({ amountMinor: val, start: m.index, end: m.index + m[0].length })
      }
    }
    for (const m of text.matchAll(VND_SUFFIXED_PLAIN_REGEX)) {
      if (m.index === undefined) continue
      const start = m.index
      const end = start + m[0].length
      if (results.some((r) => r.start <= end && start <= r.end)) continue
      const val = Number(m[1])
      if (Number.isFinite(val) && val >= 1_000 && val <= 500_000_000) {
        results.push({ amountMinor: val, start, end })
      }
    }
  } else if (code === 'JPY') {
    for (const m of text.matchAll(JPY_PRICE_REGEX)) {
      if (m.index === undefined) continue
      const val = Number(m[1].replace(/,/g, ''))
      if (Number.isFinite(val) && val >= 50 && val <= 5_000_000) {
        results.push({ amountMinor: val, start: m.index, end: m.index + m[0].length })
      }
    }
  } else {
    for (const m of text.matchAll(DECIMAL_PRICE_REGEX)) {
      if (m.index === undefined) continue
      const major = Number(m[1])
      const minor = Number(m[2])
      const totalMinor = major * 100 + minor
      if (Number.isFinite(totalMinor) && totalMinor >= 1 && totalMinor <= 50_000_000) {
        results.push({ amountMinor: totalMinor, start: m.index, end: m.index + m[0].length })
      }
    }
  }

  return results.sort((a, b) => a.start - b.start)
}

function extractTotal(rows: OcrRow[], currencyCode: string): number | null {
  for (let i = rows.length - 1; i >= 0; i--) {
    const norm = normalizeVietnamese(rows[i].fullText)
    if (EXCLUDED_TOTAL_PHRASES.some((p) => norm.includes(p))) continue
    if (EXCLUDED_TOTAL_WORDS.some((w) => containsWord(norm, w))) continue
    const isTotalRow =
      STRONG_TOTAL_PHRASES.some((p) => norm.includes(p)) ||
      STRONG_TOTAL_WORDS.some((w) => containsWord(norm, w))
    if (!isTotalRow) continue

    const prices = extractPrices(rows[i].fullText, currencyCode)
    if (prices.length > 0) {
      return prices[prices.length - 1].amountMinor
    }
    if (i + 1 < rows.length) {
      const nextNorm = normalizeVietnamese(rows[i + 1].fullText)
      const nextExcluded =
        EXCLUDED_TOTAL_PHRASES.some((p) => nextNorm.includes(p)) ||
        EXCLUDED_TOTAL_WORDS.some((w) => containsWord(nextNorm, w))
      if (!nextExcluded) {
        const nextPrices = extractPrices(rows[i + 1].fullText, currencyCode)
        if (nextPrices.length > 0) {
          return nextPrices[nextPrices.length - 1].amountMinor
        }
      }
    }
  }
  return null
}

function extractSmartMaxAmount(rows: OcrRow[], currencyCode: string, medianHeight: number): number | null {
  const candidates: Array<{ amountMinor: number; isTallFont: boolean; rowIndex: number }> = []
  for (let i = 0; i < rows.length; i++) {
    const row = rows[i]
    const text = row.fullText
    const norm = normalizeVietnamese(text)
    if (!norm) continue
    if (SMART_MAX_EXCLUDED_PHRASES.some((p) => norm.includes(p))) continue
    if (SMART_MAX_EXCLUDED_WORDS.some((w) => containsWord(norm, w))) continue
    if (DATE_DMY_REGEX.test(text) || DATE_YMD_REGEX.test(text)) continue
    if (LONG_CODE_REGEX.test(text)) continue
    if (TIME_REGEX.test(text) && !/[€$đĐ]/.test(text)) continue

    const prices = extractPrices(text, currencyCode)
    if (prices.length === 0) continue
    const rowMax = Math.max(...prices.map((p) => p.amountMinor))
    if (rowMax <= 0) continue

    candidates.push({
      amountMinor: rowMax,
      isTallFont: row.maxHeight >= medianHeight * 1.15,
      rowIndex: i,
    })
  }
  if (candidates.length === 0) return null
  candidates.sort((a, b) => {
    if (b.amountMinor !== a.amountMinor) return b.amountMinor - a.amountMinor
    if (b.isTallFont !== a.isTallFont) return Number(b.isTallFont) - Number(a.isTallFont)
    return b.rowIndex - a.rowIndex
  })
  return candidates[0].amountMinor
}

function extractLineItems(
  rows: OcrRow[],
  currencyCode: string,
  merchantName: string | null,
  grandTotalMinor: number | null,
  medianHeight: number
): ParsedReceiptItem[] {
  const normMerchant = merchantName ? normalizeVietnamese(merchantName) : ''
  const items: ParsedReceiptItem[] = []

  for (const row of rows) {
    if (row.maxHeight >= medianHeight * 1.3) continue
    const text = row.fullText
    const norm = normalizeVietnamese(text)
    if (!norm) continue
    if (normMerchant && norm === normMerchant) continue
    if (NON_ITEM_PHRASES.some((p) => norm.includes(p))) continue
    if (NON_ITEM_WORDS.some((w) => containsWord(norm, w))) continue
    if (DATE_DMY_REGEX.test(text) || DATE_YMD_REGEX.test(text)) continue
    if (LONG_CODE_REGEX.test(text)) continue

    const prices = extractPrices(text, currencyCode)
    if (prices.length === 0) continue
    const rightmost = prices[prices.length - 1]
    if (rightmost.amountMinor <= 0) continue
    if (grandTotalMinor !== null && grandTotalMinor > 0 && rightmost.amountMinor > grandTotalMinor) continue

    let rawName = text.slice(0, prices[0].start).trim()
    let qtyPrefix = ''
    const leadQty = /^(\d{1,2})\s*[xX×]\s+/.exec(rawName)
    if (leadQty) {
      const qtyVal = Number(leadQty[1])
      if (qtyVal > 1) qtyPrefix = `${qtyVal}× `
      rawName = rawName.slice(leadQty[0].length).trim()
    } else if (prices.length >= 2) {
      const trailQty = /\s+[xX×]?\s*(\d{1,2})\s*$/.exec(rawName)
      if (trailQty) {
        const qtyVal = Number(trailQty[1])
        if (qtyVal > 1) qtyPrefix = `${qtyVal}× `
        rawName = rawName.slice(0, trailQty.index).trim()
      }
    }

    rawName = rawName
      .replace(/^\d{1,2}[.)]\s+/, '')
      .replace(/[.:;\-–]+$/, '')
      .trim()

    const letterCount = (rawName.match(/\p{L}/gu) ?? []).length
    if (rawName.length < 2 || letterCount < 2) continue

    items.push({
      name: `${qtyPrefix}${rawName}`,
      unitPriceMinor: rightmost.amountMinor,
      quantity: 1,
    })
  }
  return items
}

function predictCategoryId(
  merchant: string | null,
  items: ParsedReceiptItem[],
  categories: Category[]
): string | null {
  const expenseCats = categories.filter((c) => !c.isDeleted && c.type === 'EXPENSE')
  if (expenseCats.length === 0) return null
  const text = normalizeVietnamese([merchant ?? '', ...items.slice(0, 6).map((i) => i.name)].join(' '))

  const findCat = (normName: string) =>
    expenseCats.find((c) => normalizeVietnamese(c.name) === normName)?.id ?? null

  if (/\b(coffee|starbucks|cafe|ca phe|highlands|espresso|latte|tra sua)\b/.test(text)) {
    return findCat('ca phe & do uong') ?? expenseCats[0].id
  }
  if (/\b(winmart|carrefour|esselunga|conad|coop|lidl|aldi|monoprix|auchan|rewe|edeka|sieu thi|supermarket|aeon|uniqlo|zara)\b/.test(text)) {
    return findCat('mua sam') ?? expenseCats[0].id
  }
  if (/\b(farmacia|pharmacie|pharmacy|thuoc|apotheke)\b/.test(text)) {
    return findCat('suc khoe') ?? expenseCats[0].id
  }
  if (/\b(trattoria|pizzeria|ristorante|restaurant|bistro|kebab|tacos|pho|bun|com|bakery|boulangerie)\b/.test(text)) {
    return findCat('an uong') ?? expenseCats[0].id
  }
  return findCat('an uong') ?? expenseCats[0].id
}

export function translateItemsWithOfflineGlossary(
  items: ParsedReceiptItem[],
  targetLang: AppLanguage
): { items: ParsedReceiptItem[]; translatedCount: number } {
  let translatedCount = 0
  const mapped = items.map((item) => {
    const source = item.originalName ?? item.name
    const qtyPrefixMatch = /^(\d+×\s+)/.exec(source)
    const prefix = qtyPrefixMatch ? qtyPrefixMatch[1] : ''
    const cleanSource = qtyPrefixMatch ? source.slice(prefix.length) : source
    const norm = normalizeVietnamese(cleanSource)

    for (const entry of GROCERY_GLOSSARY) {
      if (entry.pattern.test(norm)) {
        const translatedCore = targetLang === 'en' ? entry.en : entry.vi
        const translatedFull = `${prefix}${translatedCore}`
        if (translatedFull.toLowerCase() !== source.toLowerCase()) {
          translatedCount += 1
          return { ...item, name: translatedFull, originalName: source }
        }
      }
    }
    return item
  })
  return { items: mapped, translatedCount }
}

export function parseReceiptOcrLines(
  lines: OcrTextLine[],
  categories: Category[],
  accounts: Account[],
  defaultCurrency = 'VND'
): ReceiptParseResult {
  const cleanLines = lines.filter((l) => l.text.trim().length > 0)
  const activeAccounts = accounts.filter((a) => !a.isDeleted)

  if (cleanLines.length === 0) {
    return {
      merchantName: null,
      currencyCode: defaultCurrency,
      totalAmountMinor: null,
      transactionDate: null,
      items: [],
      suggestedCategoryId: categories.find((c) => !c.isDeleted && c.type === 'EXPENSE')?.id ?? null,
      suggestedAccountId:
        activeAccounts.find((a) => a.currencyCode.toUpperCase() === defaultCurrency.toUpperCase())?.id ??
        activeAccounts[0]?.id ??
        null,
      rawLineCount: 0,
      totalMethod: 'NONE',
      detectedLanguage: null,
    }
  }

  const heights = cleanLines.map((l) => Math.max(1, l.bottom - l.top)).sort((a, b) => a - b)
  const medianHeight = heights[Math.floor(heights.length / 2)]
  const rows = groupIntoRows(cleanLines, medianHeight)
  const allText = rows.map((r) => r.fullText).join('\n')
  const currencyCode = detectCurrency(allText, defaultCurrency)
  const detectedLanguage = detectLanguageHint(allText)
  const merchantName = extractMerchant(rows)
  const transactionDate = extractDate(rows)

  // Tier 1: Multilingual Total Keywords
  const tier1Total = extractTotal(rows, currencyCode)
  const items = extractLineItems(rows, currencyCode, merchantName, tier1Total, medianHeight)
  const itemsSum = items.reduce((sum, it) => sum + it.unitPriceMinor, 0)

  // Tier 2 (Item sum) & Tier 3 (Smart Max-Amount fallback)
  let resolvedTotal: number | null = null
  let totalMethod: TotalDetectionMethod = 'NONE'
  if (tier1Total !== null && tier1Total > 0) {
    resolvedTotal = tier1Total
    totalMethod = 'KEYWORD_MATCH'
  } else {
    const smartMax = extractSmartMaxAmount(rows, currencyCode, medianHeight)
    if (items.length >= 2 && itemsSum > 0 && (smartMax === null || itemsSum >= smartMax)) {
      resolvedTotal = itemsSum
      totalMethod = 'ITEM_SUM'
    } else if (smartMax !== null && smartMax > 0 && (itemsSum === 0 || smartMax > itemsSum)) {
      resolvedTotal = smartMax
      totalMethod = 'SMART_MAX_AMOUNT'
    } else if (itemsSum > 0) {
      resolvedTotal = itemsSum
      totalMethod = 'ITEM_SUM'
    }
  }

  const suggestedCategoryId = predictCategoryId(merchantName, items, categories)
  const suggestedAccountId =
    activeAccounts.find((a) => a.currencyCode.toUpperCase() === currencyCode.toUpperCase())?.id ??
    activeAccounts[0]?.id ??
    null

  return {
    merchantName,
    currencyCode,
    totalAmountMinor: resolvedTotal,
    transactionDate,
    items,
    suggestedCategoryId,
    suggestedAccountId,
    rawLineCount: cleanLines.length,
    totalMethod,
    detectedLanguage,
  }
}

export const SAMPLE_WINMART_VND: OcrTextLine[] = [
  { text: 'WinMart+ Cầu Giấy', left: 120, top: 40, right: 680, bottom: 82 },
  { text: 'PHIẾU THANH TOÁN', left: 200, top: 96, right: 600, bottom: 128 },
  { text: 'Ngày: 08/12/2026 11:42', left: 40, top: 140, right: 460, bottom: 170 },
  { text: 'Sữa tươi Vinamilk 1L', left: 40, top: 200, right: 460, bottom: 232 },
  { text: '36.000', left: 610, top: 203, right: 740, bottom: 234 },
  { text: 'Thịt ba chỉ MeatDeli', left: 40, top: 250, right: 470, bottom: 282 },
  { text: '89.000', left: 610, top: 252, right: 740, bottom: 284 },
  { text: 'Rau cải ngọt hữu cơ', left: 40, top: 300, right: 460, bottom: 332 },
  { text: '22.000', left: 610, top: 302, right: 740, bottom: 333 },
  { text: '2x Bánh mì sandwich', left: 40, top: 350, right: 460, bottom: 382 },
  { text: '38.000', left: 610, top: 351, right: 740, bottom: 383 },
  { text: 'TỔNG CỘNG', left: 40, top: 420, right: 310, bottom: 456 },
  { text: '185.000 đ', left: 560, top: 422, right: 740, bottom: 458 },
  { text: 'Tiền khách đưa', left: 40, top: 470, right: 340, bottom: 500 },
  { text: '200.000', left: 600, top: 472, right: 740, bottom: 502 },
  { text: 'Tiền thừa', left: 40, top: 515, right: 260, bottom: 545 },
  { text: '15.000', left: 620, top: 517, right: 740, bottom: 547 },
]

export const SAMPLE_CARREFOUR_EUR: OcrTextLine[] = [
  { text: 'CARREFOUR EXPRESS PARIS', left: 90, top: 40, right: 710, bottom: 82 },
  { text: '14 Rue de Tolbiac 75013', left: 140, top: 96, right: 660, bottom: 126 },
  { text: 'Date: 08/12/2026 18:15', left: 40, top: 140, right: 430, bottom: 170 },
  { text: 'Baguette Tradition', left: 40, top: 200, right: 440, bottom: 230 },
  { text: '1,40 €', left: 620, top: 202, right: 740, bottom: 232 },
  { text: 'Lait Bio Demi-Ecreme', left: 40, top: 248, right: 470, bottom: 278 },
  { text: '1,85 €', left: 620, top: 250, right: 740, bottom: 280 },
  { text: '2x Avocats Hass', left: 40, top: 296, right: 420, bottom: 326 },
  { text: '3,50 €', left: 620, top: 298, right: 740, bottom: 328 },
  { text: 'Cafe Espresso Grains', left: 40, top: 344, right: 470, bottom: 374 },
  { text: '4,25 €', left: 620, top: 346, right: 740, bottom: 376 },
  { text: 'TOTAL TTC', left: 40, top: 412, right: 290, bottom: 448 },
  { text: '11,00 €', left: 590, top: 414, right: 740, bottom: 450 },
  { text: 'TVA 5.5%', left: 40, top: 464, right: 240, bottom: 492 },
  { text: '0,57 €', left: 620, top: 466, right: 740, bottom: 494 },
  { text: 'CB SANS CONTACT', left: 40, top: 510, right: 360, bottom: 540 },
  { text: '11,00 €', left: 590, top: 512, right: 740, bottom: 542 },
]

export const SAMPLE_ESSELUNGA_IT: OcrTextLine[] = [
  { text: 'ESSELUNGA MILANO', left: 120, top: 40, right: 660, bottom: 82 },
  { text: 'Via Lorenteggio 219', left: 150, top: 96, right: 610, bottom: 124 },
  { text: 'P.IVA 01255720169', left: 160, top: 134, right: 580, bottom: 160 },
  { text: 'DOCUMENTO COMMERCIALE', left: 120, top: 170, right: 640, bottom: 198 },
  { text: '09/12/2026 19:22', left: 40, top: 208, right: 390, bottom: 236 },
  { text: "Olio Extra Vergine d'Oliva", left: 40, top: 260, right: 500, bottom: 290 },
  { text: '6,50 €', left: 620, top: 262, right: 740, bottom: 292 },
  { text: 'Acqua Naturale 1.5L', left: 40, top: 308, right: 460, bottom: 338 },
  { text: '1,45 €', left: 620, top: 310, right: 740, bottom: 340 },
  { text: 'Prosciutto Crudo Parma', left: 40, top: 356, right: 480, bottom: 386 },
  { text: '4,20 €', left: 620, top: 358, right: 740, bottom: 388 },
  { text: 'Pasta Barilla Rigatoni', left: 40, top: 404, right: 470, bottom: 434 },
  { text: '2,20 €', left: 620, top: 406, right: 740, bottom: 436 },
  { text: 'SUBTOTALE', left: 40, top: 462, right: 260, bottom: 490 },
  { text: '14,35 €', left: 600, top: 464, right: 740, bottom: 492 },
  { text: 'TOTALE COMPLESSIVO', left: 40, top: 512, right: 420, bottom: 552 },
  { text: '14,35 €', left: 580, top: 514, right: 740, bottom: 554 },
  { text: 'CONTANTI', left: 40, top: 568, right: 240, bottom: 596 },
  { text: '20,00 €', left: 600, top: 570, right: 740, bottom: 598 },
  { text: 'RESTO', left: 40, top: 612, right: 200, bottom: 640 },
  { text: '5,65 €', left: 620, top: 614, right: 740, bottom: 642 },
  { text: 'IVA 10% 1,30', left: 40, top: 658, right: 310, bottom: 684 },
]
