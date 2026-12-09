import type {
  Account,
  Category,
  KeywordRule,
  NoteBulkParseResult,
  NoteImportEntry,
  NoteSkippedLine,
  QuickAddParseResult,
  Transaction,
  TransactionSource,
  TransactionType,
} from './types'
import { localDateKey, normalizeVietnamese } from './currency'

interface CategoryHint {
  categoryNameNormalized: string
  type: 'EXPENSE' | 'INCOME'
  keywords: string[]
}

const INCOME_KEYWORDS = [
  'luong', 'thuong', 'nhan duoc', 'nhan tien', 'duoc cho', 'hoan tien',
  'cashback', 'co tuc', 'lai ngan hang', 'lai tiet kiem', 'ban do', 'ban hang',
  'thu hoi', 'tien ve', 'freelance', 'thu nhap', 'duoc tang', 'li xi',
  'salary', 'paycheck', 'bonus', 'refund', 'dividend', 'interest', 'income', 'reimbursement',
]

const TRANSFER_CUES = [
  'chuyen sang', 'chuyen qua', 'chuyen vao', 'chuyen den',
  'rut tu', 'nap vao', 'tu vi',
  'transfer to', 'transfer from', 'move to', 'send to', 'withdraw from', 'top up',
]

const BUILT_IN_HINTS: CategoryHint[] = [
  {
    categoryNameNormalized: 'ca phe & do uong',
    type: 'EXPENSE',
    keywords: [
      'cafe', 'ca phe', 'cf', 'coffee', 'latte', 'espresso', 'cappuccino', 'tea', 'drinks', 'drink', 'bar',
      'tra sua', 'trasua', 'highlands', 'phuc long', 'starbucks', 'katinat', 'phe la', 'the coffee house',
      'cong ca phe', 'sinh to', 'nuoc ep', 'tra chanh', 'tra dao', 'matcha', 'bia', 'beer', 'nhau', 'coca',
    ],
  },
  {
    categoryNameNormalized: 'an uong',
    type: 'EXPENSE',
    keywords: [
      'an sang', 'an trua', 'an toi', 'an vat', 'an dem', 'an uong', 'di an',
      'breakfast', 'lunch', 'dinner', 'brunch', 'food', 'meal', 'restaurant', 'bakery', 'snack', 'groceries', 'grocery',
      'pho', 'bun', 'com', 'banh mi', 'banh cuon', 'xoi', 'chao', 'mi', 'hu tieu', 'lau', 'nuong', 'bbq',
      'sushi', 'pizza', 'burger', 'ga ran', 'kfc', 'grabfood', 'shopeefood', 'di cho', 'tien di cho',
      'rau', 'thit', 'ca', 'trung', 'kebab', 'tacos', 'taco', 'trai cay', 'hoa qua', 'sua', 'banh',
    ],
  },
  {
    categoryNameNormalized: 'di chuyen',
    type: 'EXPENSE',
    keywords: [
      'xang', 'do xang', 'grab', 'be', 'xanh sm', 'taxi', 'xe om',
      'uber', 'lyft', 'bolt', 'train', 'flight', 'subway', 'fuel', 'parking', 'transport', 'commute',
      'gui xe', 've xe', 'xe buyt', 'bus', 'metro', 'tau', 've may bay', 'sua xe', 'di lai',
    ],
  },
  {
    categoryNameNormalized: 'mua sam',
    type: 'EXPENSE',
    keywords: [
      'shopee', 'lazada', 'tiki', 'tiktok shop', 'sieu thi', 'winmart', 'amazon', 'shopping', 'clothes', 'shoes',
      'supermarket', 'carrefour', 'mall', 'ikea', 'bach hoa xanh', 'circle k', 'aeon', 'uniqlo', 'zara',
      'quan ao', 'giay', 'dep', 'tui', 'mua sam', 'my pham', 'do gia dung', 'mua ao', 'mua quan', 'mua do',
      'may say', 'chao', 'noi', 'mu', 'non', 'mua dien thoai', 'tem', 'gui tem',
    ],
  },
  {
    categoryNameNormalized: 'nha o & hoa don',
    type: 'EXPENSE',
    keywords: [
      'tien nha', 'tien tro', 'thue nha', 'thue phong', 'phong tro', 'reserve phong', 'dat coc phong', 'coc phong',
      'bao hiem nha', 'tien dien', 'dien', 'rent', 'electricity', 'water bill', 'phone bill', 'bill', 'utility',
      'subscription', 'tien nuoc', 'nuoc', 'wifi', 'internet', 'mang', 'fpt', 'vnpt', 'viettel', '4g', '5g',
      'nap dien thoai', 'tien dien thoai', 'cuoc dien thoai', 'forfait', 'hoa don', 'icloud', 'netflix', 'spotify', 'chatgpt',
    ],
  },
  {
    categoryNameNormalized: 'giai tri',
    type: 'EXPENSE',
    keywords: [
      'xem phim', 'cgv', 'lotte cinema', 've phim', 'movie', 'cinema', 'hotel', 'travel', 'concert',
      'ticket', 'entertainment', 'game', 'steam', 'bida', 'bowling', 'karaoke', 'du lich', 'khach san', 'giai tri',
    ],
  },
  {
    categoryNameNormalized: 'suc khoe',
    type: 'EXPENSE',
    keywords: [
      'thuoc', 'nha thuoc', 'long chau', 'pharmacity', 'kham benh', 'benh vien', 'pharmacy', 'doctor', 'hospital',
      'dentist', 'medicine', 'fitness', 'health', 'haircut', 'insurance', 'bac si', 'nha khoa', 'gym', 'tap gym',
      'yoga', 'cau long', 'da bong', 'bong da', 'quy bong da', 'pickleball', 'cat toc', 'spa', 'suc khoe', 'bao hiem',
    ],
  },
  {
    categoryNameNormalized: 'giao duc',
    type: 'EXPENSE',
    keywords: [
      'hoc phi', 'sach', 'vo', 'khoa hoc', 'udemy', 'coursera', 'ielts', 'tuition', 'book', 'books', 'course',
      'education', 'stationery', 'tieng anh', 'van phong pham', 'in an', 'giao duc',
    ],
  },
  {
    categoryNameNormalized: 'qua tang & hieu hi',
    type: 'EXPENSE',
    keywords: [
      'mung cuoi', 'dam cuoi', 'sinh nhat', 'tang qua', 'qua tang', 'li xi', 'gift', 'gifts', 'birthday',
      'wedding', 'charity', 'donation', 'tu thien', 'ung ho', 'bieu', 'cho bo me', 'gui gia dinh',
      'mua qua', 'qua cho', 'cho me', 'cho bo', 'cho ngy', 'do cho ngy',
    ],
  },
  { categoryNameNormalized: 'luong', type: 'INCOME', keywords: ['luong', 'salary', 'paycheck', 'ung luong', 'freelance', 'project'] },
  { categoryNameNormalized: 'thuong', type: 'INCOME', keywords: ['thuong', 'bonus', 'kpi', 'hoa hong', 'commission'] },
  { categoryNameNormalized: 'dau tu & lai', type: 'INCOME', keywords: ['co tuc', 'dividend', 'stock', 'investment', 'interest', 'chung khoan', 'lai', 'tiet kiem', 'crypto', 'dau tu'] },
  { categoryNameNormalized: 'hoan tien & qua', type: 'INCOME', keywords: ['hoan tien', 'refund', 'reimbursement', 'cashback', 'duoc cho', 'duoc tang', 'li xi', 'qua'] },
]

const ACCOUNT_ALIASES: Record<string, string[]> = {
  vietcombank: ['vcb', 'vietcombank'],
  techcombank: ['tcb', 'techcombank', 'techcom'],
  'mb bank': ['mbbank', 'mb bank', 'mb'],
  'bnp paribas': ['bnp', 'bnp paribas', 'paribas'],
  revolut: ['revolut'],
  wise: ['wise'],
  momo: ['momo'],
  zalopay: ['zalopay', 'zalo pay'],
  'tien mat': ['tien mat', 'cash', 'vi tien mat'],
  cash: ['cash', 'tien mat', 'vi tien mat'],
}

function escapeRegExp(s: string): string {
  return s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

function findWholePhraseIndex(haystack: string, needle: string): number {
  if (!needle) return -1
  const re = new RegExp(`(?<![a-z0-9])${escapeRegExp(needle)}(?![a-z0-9])`, 'i')
  const match = re.exec(haystack)
  return match ? match.index : -1
}

function containsWholePhrase(haystack: string, needle: string): boolean {
  return findWholePhraseIndex(haystack, needle) >= 0
}

function cleanNoteText(raw: string): string {
  const collapsed = raw
    .replace(/\s+/g, ' ')
    .replace(/^[\s\-,. :;+]+|[\s\-,. :;+]+$/g, '')
  if (!collapsed) return ''
  return collapsed.charAt(0).toUpperCase() + collapsed.slice(1)
}

function mapCurrencySymbolToCode(token: string): string {
  switch (token.toLowerCase()) {
    case '€':
    case 'eur':
    case 'euro':
    case 'euros':
    case 'eu':
      return 'EUR'
    case '$':
    case 'usd':
      return 'USD'
    case '£':
    case 'gbp':
      return 'GBP'
    case '¥':
    case 'jpy':
      return 'JPY'
    default:
      return 'VND'
  }
}

export function predictCategory(
  normalizedText: string,
  type: 'EXPENSE' | 'INCOME',
  categories: Category[],
  learnedRules: KeywordRule[] = []
): Category | null {
  const typed = categories.filter((c) => !c.isDeleted && c.type === type)
  if (!typed.length) return null
  const byId = new Map(typed.map((c) => [c.id, c]))

  const learned = learnedRules
    .filter((r) => !r.isDeleted && r.type === type && byId.has(r.categoryId) && r.keyword.trim() && containsWholePhrase(normalizedText, r.keyword))
    .sort((a, b) => b.keyword.length - a.keyword.length || b.usageCount - a.usageCount)[0]
  if (learned) return byId.get(learned.categoryId) ?? null

  const direct = typed.find((cat) => {
    const norm = normalizeVietnamese(cat.name)
    return norm.length >= 3 && containsWholePhrase(normalizedText, norm)
  })
  if (direct) return direct

  let bestCat: Category | null = null
  let bestScore = 0
  for (const hint of BUILT_IN_HINTS) {
    if (hint.type !== type) continue
    const matched = hint.keywords
      .filter((kw) => containsWholePhrase(normalizedText, kw))
      .sort((a, b) => b.length - a.length)[0]
    if (matched && matched.length > bestScore) {
      const cat = typed.find((c) => normalizeVietnamese(c.name) === hint.categoryNameNormalized)
      if (cat) {
        bestCat = cat
        bestScore = matched.length
      }
    }
  }
  return bestCat ?? typed[typed.length - 1] ?? null
}

function extractAmountWithCurrency(text: string): {
  amountMinor: number | null
  currencyCode: string | null
  sign: '+' | '-' | null
  cleanedText: string
} {
  const foreignPrefixRe = /(?<![a-z0-9/])([+-]?)\s*(€|\$|£|¥)\s*(\d+(?:[.,]\d{1,2})?)(?![a-z0-9/])/gi
  const foreignSuffixRe = /(?<![a-z0-9/])([+-]?)\s*(\d+(?:[.,]\d{1,2})?)\s*(€|euros|euro|eur|eu|\$|usd|£|gbp|¥|jpy)(?![a-z0-9/])/gi

  interface MatchSpan {
    start: number
    end: number
    sign: string
    sym: string
    num: string
  }

  const spans: MatchSpan[] = []
  let m: RegExpExecArray | null
  while ((m = foreignPrefixRe.exec(text)) !== null) {
    spans.push({ start: m.index, end: m.index + m[0].length, sign: m[1], sym: m[2], num: m[3] })
  }
  while ((m = foreignSuffixRe.exec(text)) !== null) {
    const start = m.index
    const end = m.index + m[0].length
    const overlaps = spans.some((s) => s.start < end && start < s.end)
    if (!overlaps) {
      spans.push({ start, end, sign: m[1], sym: m[3], num: m[2] })
    }
  }

  if (spans.length > 0) {
    spans.sort((a, b) => a.start - b.start)
    let sumMinor = 0
    let firstSign: '+' | '-' | null = null
    let detectedCode = 'EUR'
    spans.forEach((s, idx) => {
      if (idx === 0 && (s.sign === '+' || s.sign === '-')) firstSign = s.sign
      const code = mapCurrencySymbolToCode(s.sym)
      detectedCode = code
      const factor = code === 'JPY' ? 1 : 100
      const major = Number.parseFloat(s.num.replace(',', '.')) || 0
      sumMinor += Math.round(major * factor)
    })
    let cleaned = text
    for (let i = spans.length - 1; i >= 0; i--) {
      cleaned = cleaned.slice(0, spans[i].start) + cleaned.slice(spans[i].end)
    }
    cleaned = cleaned.replace(/\s*\+\s*/g, ' ').trim()
    return { amountMinor: sumMinor > 0 ? sumMinor : null, currencyCode: detectedCode, sign: firstSign, cleanedText: cleaned }
  }

  // Vietnamese explicit units ("1tr2", "1.5tr", "2tr5", "45k", "150.000đ")
  const unitRe = /(?<![a-z0-9/])([+-]?)\s*(\d+(?:[.,]\d+)?)\s*(tr|triệu|trieu|củ|cu|m|k|nghìn|nghin|ngàn|ngan|cành|canh|xị|xi|đ|d|vnd|vnđ)\s*(\d{1,3}|rưỡi|ruoi)?(?![a-z0-9/])/gi
  const unitMatches: Array<{ start: number; end: number; sign: string; num: string; unit: string; trail: string }> = []
  while ((m = unitRe.exec(text)) !== null) {
    unitMatches.push({
      start: m.index,
      end: m.index + m[0].length,
      sign: m[1],
      num: m[2],
      unit: m[3],
      trail: m[4] ?? '',
    })
  }
  if (unitMatches.length > 0) {
    let sum = 0
    let firstSign: '+' | '-' | null = null
    unitMatches.forEach((u, idx) => {
      if (idx === 0 && (u.sign === '+' || u.sign === '-')) firstSign = u.sign
      const unitNorm = normalizeVietnamese(u.unit)
      const mult =
        unitNorm === 'tr' || unitNorm === 'trieu' || unitNorm === 'cu' || unitNorm === 'm'
          ? 1_000_000
          : unitNorm === 'k' || unitNorm === 'nghin' || unitNorm === 'ngan' || unitNorm === 'canh'
            ? 1_000
            : unitNorm === 'xi'
              ? 100_000
              : 1
      if (mult === 1) {
        const val = Number.parseInt(u.num.replace(/[.,]/g, ''), 10)
        if (Number.isFinite(val) && val > 0) sum += val
      } else {
        const hasDecimal = u.num.includes('.') || u.num.includes(',')
        const base = Number.parseFloat(u.num.replace(',', '.'))
        if (Number.isFinite(base)) {
          let value = Math.round(base * mult)
          if (!hasDecimal && u.trail) {
            const tn = normalizeVietnamese(u.trail)
            if (tn === 'ruoi') value += mult / 2
            else if (/^\d+$/.test(tn)) value += Math.round((Number.parseInt(tn, 10) / Math.pow(10, tn.length)) * mult)
          }
          if (value > 0) sum += value
        }
      }
    })
    let cleaned = text
    for (let i = unitMatches.length - 1; i >= 0; i--) {
      cleaned = cleaned.slice(0, unitMatches[i].start) + cleaned.slice(unitMatches[i].end)
    }
    cleaned = cleaned.replace(/\s*\+\s*/g, ' ').trim()
    return { amountMinor: sum > 0 ? sum : null, currencyCode: sum > 0 ? 'VND' : null, sign: firstSign, cleanedText: cleaned }
  }

  // Plain thousands >= 1000
  const masked = text.replace(
    /\b(tháng|thang|ngày|ngay|tuần|tuan|week|quận|quan|lần|lan|số|so)\s+\d{1,2}\b/gi,
    (match) => ' '.repeat(match.length)
  )
  const plainRe = /(?<![a-z0-9/])([+-]?)\s*(\d{1,3}(?:[.,]\d{3})+|\d{4,10})(?![a-z0-9/])/g
  const plainMatches: Array<{ start: number; end: number; sign: string; digits: number }> = []
  while ((m = plainRe.exec(masked)) !== null) {
    const val = Number.parseInt(m[2].replace(/[.,]/g, ''), 10)
    if (Number.isFinite(val) && val >= 1000) {
      plainMatches.push({ start: m.index, end: m.index + m[0].length, sign: m[1], digits: val })
    }
  }
  if (plainMatches.length > 0) {
    let sum = 0
    let firstSign: '+' | '-' | null = null
    plainMatches.forEach((p, idx) => {
      if (idx === 0 && (p.sign === '+' || p.sign === '-')) firstSign = p.sign
      sum += p.digits
    })
    let cleaned = text
    for (let i = plainMatches.length - 1; i >= 0; i--) {
      cleaned = cleaned.slice(0, plainMatches[i].start) + cleaned.slice(plainMatches[i].end)
    }
    cleaned = cleaned.replace(/\s*\+\s*/g, ' ').trim()
    return { amountMinor: sum > 0 ? sum : null, currencyCode: 'VND', sign: firstSign, cleanedText: cleaned }
  }

  return { amountMinor: null, currencyCode: null, sign: null, cleanedText: text }
}

function findMentionedAccounts(normalizedText: string, accounts: Account[]): Account[] {
  const hits: Array<{ idx: number; account: Account }> = []
  for (const acc of accounts) {
    if (acc.isArchived || acc.isDeleted) continue
    const normName = normalizeVietnamese(acc.name)
    const candidates = [normName, ...(ACCOUNT_ALIASES[normName] ?? [])]
    let minIdx = Number.POSITIVE_INFINITY
    for (const alias of candidates) {
      const i = findWholePhraseIndex(normalizedText, alias)
      if (i >= 0 && i < minIdx) minIdx = i
    }
    if (Number.isFinite(minIdx)) hits.push({ idx: minIdx, account: acc })
  }
  return hits.sort((a, b) => a.idx - b.idx).map((h) => h.account)
}

function extractInlineQuickDate(text: string, now: Date): { date: Date; label: string; remainder: string } {
  const kwRe = /\b(hôm qua|hom qua|hôm kia|hom kia|hôm nay|hom nay|yesterday|today)\b/i
  const kwMatch = kwRe.exec(text)
  if (kwMatch) {
    const kw = normalizeVietnamese(kwMatch[1])
    const d = new Date(now)
    let label = 'Hôm nay'
    if (kw.includes('hom kia')) {
      d.setDate(d.getDate() - 2)
      label = 'Hôm kia'
    } else if (kw.includes('hom qua') || kw === 'yesterday') {
      d.setDate(d.getDate() - 1)
      label = 'Hôm qua'
    }
    const rem = (text.slice(0, kwMatch.index) + ' ' + text.slice(kwMatch.index + kwMatch[0].length)).trim()
    return { date: d, label, remainder: rem }
  }

  const dmyRe = /\b(\d{1,2})[/-](\d{1,2})(?:[/-](\d{2,4}))?\b/
  const m = dmyRe.exec(text)
  if (m) {
    const day = Number.parseInt(m[1], 10)
    const month = Number.parseInt(m[2], 10)
    const yearRaw = m[3] ? Number.parseInt(m[3], 10) : now.getFullYear()
    const year = yearRaw < 100 ? 2000 + yearRaw : yearRaw
    if (month >= 1 && month <= 12 && day >= 1 && day <= 31) {
      const candidate = new Date(year, month - 1, day, now.getHours(), now.getMinutes(), 0, 0)
      if (candidate.getMonth() === month - 1 && candidate.getDate() === day) {
        const label = `${String(day).padStart(2, '0')}/${String(month).padStart(2, '0')}/${year}`
        const rem = (text.slice(0, m.index) + ' ' + text.slice(m.index + m[0].length)).trim()
        return { date: candidate, label, remainder: rem }
      }
    }
  }
  return { date: now, label: 'Hôm nay', remainder: text }
}

export function parseQuickAdd(
  input: string,
  categories: Category[],
  accounts: Account[],
  learnedRules: KeywordRule[] = [],
  source: TransactionSource = 'QUICK_TEXT',
  now: Date = new Date()
): QuickAddParseResult {
  const activeAccounts = accounts.filter((a) => !a.isArchived && !a.isDeleted)
  const trimmed = input.trim()
  if (!trimmed) {
    return {
      rawInput: input,
      type: 'EXPENSE',
      amount: null,
      currencyCode: activeAccounts[0]?.currencyCode ?? 'VND',
      note: '',
      suggestedCategory: null,
      suggestedAccount: activeAccounts[0] ?? null,
      suggestedToAccount: null,
      transactionTimeMillis: now.getTime(),
      dateLabel: 'Hôm nay',
      source,
    }
  }

  const { date, label, remainder: textWithoutDate } = extractInlineQuickDate(trimmed, now)
  const { amountMinor, currencyCode, sign, cleanedText } = extractAmountWithCurrency(textWithoutDate)
  const normFull = normalizeVietnamese(trimmed)
  const normRem = normalizeVietnamese(cleanedText)

  const mentionedAccounts = findMentionedAccounts(normFull, activeAccounts)
  const isTransferCue = TRANSFER_CUES.some((cue) => containsWholePhrase(normFull, cue))

  let type: TransactionType = 'EXPENSE'
  if (isTransferCue && mentionedAccounts.length >= 2) type = 'TRANSFER'
  else if (sign === '+') type = 'INCOME'
  else if (sign === '-') type = 'EXPENSE'
  else if (INCOME_KEYWORDS.some((kw) => containsWholePhrase(normFull, kw))) type = 'INCOME'

  const suggestedAccount =
    mentionedAccounts[0] ??
    activeAccounts.find((a) => currencyCode && a.currencyCode.toUpperCase() === currencyCode.toUpperCase()) ??
    activeAccounts[0] ??
    null
  const resolvedCurrency = currencyCode ?? suggestedAccount?.currencyCode ?? 'VND'
  const suggestedToAccount =
    type === 'TRANSFER'
      ? mentionedAccounts[1] ?? activeAccounts.find((a) => a.id !== suggestedAccount?.id) ?? null
      : null

  const suggestedCategory =
    type === 'TRANSFER'
      ? null
      : predictCategory(normRem || normFull, type, categories, learnedRules)

  const note = cleanNoteText(cleanedText) || suggestedCategory?.name || trimmed

  return {
    rawInput: input,
    type,
    amount: amountMinor,
    currencyCode: resolvedCurrency,
    note,
    suggestedCategory,
    suggestedAccount,
    suggestedToAccount,
    transactionTimeMillis: date.getTime(),
    dateLabel: label,
    source,
  }
}

function tryParseDateHeader(trimmedLine: string, today: Date): Date | null {
  const rel = /^(hôm nay|hom nay|hôm qua|hom qua|hôm kia|hom kia|today|yesterday)\s*:?\s*$/i.exec(trimmedLine)
  if (rel) {
    const norm = normalizeVietnamese(rel[1])
    const d = new Date(today.getFullYear(), today.getMonth(), today.getDate(), 12, 0, 0, 0)
    if (norm.includes('hom kia')) d.setDate(d.getDate() - 2)
    else if (norm.includes('hom qua') || norm === 'yesterday') d.setDate(d.getDate() - 1)
    return d
  }

  const iso = /^(?:(?:ngày|ngay|date)\s+)?(\d{4})[/.-](\d{1,2})[/.-](\d{1,2})\s*:?\s*$/i.exec(trimmedLine)
  if (iso) {
    const y = Number.parseInt(iso[1], 10)
    const m = Number.parseInt(iso[2], 10)
    const d = Number.parseInt(iso[3], 10)
    const dt = new Date(y, m - 1, d, 12, 0, 0, 0)
    if (dt.getFullYear() === y && dt.getMonth() === m - 1 && dt.getDate() === d) return dt
  }

  const dmy = /^(?:(?:ngày|ngay|date)\s+)?(\d{1,2})[/.-](\d{1,2})(?:[/.-](\d{2,4}))?\s*:?\s*(?:\([^)]*\))?\s*$/i.exec(trimmedLine)
  if (dmy) {
    const d = Number.parseInt(dmy[1], 10)
    const m = Number.parseInt(dmy[2], 10)
    const yRaw = dmy[3] ? Number.parseInt(dmy[3], 10) : today.getFullYear()
    const y = yRaw < 100 ? 2000 + yRaw : yRaw
    if (m >= 1 && m <= 12 && d >= 1 && d <= 31) {
      const dt = new Date(y, m - 1, d, 12, 0, 0, 0)
      if (dt.getFullYear() === y && dt.getMonth() === m - 1 && dt.getDate() === d) return dt
    }
  }
  return null
}

function detectDominantCurrency(lines: string[], fallback: string): string {
  const counts: Record<string, number> = { EUR: 0, USD: 0, GBP: 0, JPY: 0, VND: 0 }
  const parenRe = /\([^)]*\)/g
  const eurRe = /(?<![a-z0-9/])(?:€\s*\d|\d+(?:[.,]\d{1,2})?\s*(?:€|euros|euro|eur|eu)(?![a-z0-9/]))/gi
  const usdRe = /(?<![a-z0-9/])(?:\$\s*\d|\d+(?:[.,]\d{1,2})?\s*(?:\$|usd)(?![a-z0-9/]))/gi
  const gbpRe = /(?<![a-z0-9/])(?:£\s*\d|\d+(?:[.,]\d{1,2})?\s*(?:£|gbp)(?![a-z0-9/]))/gi
  const jpyRe = /(?<![a-z0-9/])(?:¥\s*\d|\d+(?:[.,]\d{1,2})?\s*(?:¥|jpy)(?![a-z0-9/]))/gi
  const vndRe = /(?<![a-z0-9/])\d+(?:[.,]\d+)?\s*(?:tr|triệu|trieu|củ|cu|k|nghìn|nghin|ngàn|ngan|đ|vnd|vnđ)(?![a-z0-9/])/gi

  for (const line of lines) {
    const outside = line.replace(parenRe, ' ')
    counts.EUR += (outside.match(eurRe) ?? []).length
    counts.USD += (outside.match(usdRe) ?? []).length
    counts.GBP += (outside.match(gbpRe) ?? []).length
    counts.JPY += (outside.match(jpyRe) ?? []).length
    counts.VND += (outside.match(vndRe) ?? []).length
  }

  let bestCode = fallback
  let bestVal = 0
  for (const [code, val] of Object.entries(counts)) {
    if (val > bestVal) {
      bestVal = val
      bestCode = code
    }
  }
  return bestCode
}

function tryExtractUnitlessAmount(
  coreText: string,
  currencyCode: string
): { amountMinor: number; sign: '+' | '-' | null; remaining: string } | null {
  const masked = coreText.replace(
    /\b(tuần|tuan|week|tháng|thang|ngày|ngay|quận|quan|lần|lan|số|so|bước|buoc)\s+\d{1,2}\b/gi,
    (m) => ' '.repeat(m.length)
  )
  const exprRe = /([+-]?)\s*(\d+(?:[.,]\d{1,2})?)(?:\s*\+\s*(\d+(?:[.,]\d{1,2})?))*/g
  const colonIdx = masked.lastIndexOf(':')

  let matchStart = -1
  let matchEnd = -1
  let firstSign: '+' | '-' | null = null

  if (colonIdx >= 0 && colonIdx + 1 < masked.length) {
    const sub = masked.slice(colonIdx + 1)
    const m = exprRe.exec(sub)
    if (m) {
      matchStart = colonIdx + 1 + m.index
      matchEnd = matchStart + m[0].length
      if (m[1] === '+' || m[1] === '-') firstSign = m[1]
    }
  }

  if (matchStart < 0) {
    exprRe.lastIndex = 0
    let m: RegExpExecArray | null
    while ((m = exprRe.exec(masked)) !== null) {
      matchStart = m.index
      matchEnd = m.index + m[0].length
      firstSign = m[1] === '+' || m[1] === '-' ? m[1] : null
    }
  }

  if (matchStart < 0) return null
  const exprText = coreText.slice(matchStart, matchEnd)
  const nums = (exprText.match(/\d+(?:[.,]\d{1,2})?/g) ?? [])
    .map((s) => Number.parseFloat(s.replace(',', '.')))
    .filter((n) => Number.isFinite(n))
  if (!nums.length) return null

  const sumMajor = nums.reduce((a, b) => a + b, 0)
  if (sumMajor <= 0) return null

  const upper = currencyCode.toUpperCase()
  const minor =
    upper === 'VND'
      ? sumMajor >= 1000
        ? Math.round(sumMajor)
        : 0
      : upper === 'JPY'
        ? Math.round(sumMajor)
        : Math.round(sumMajor * 100)
  if (minor <= 0) return null

  const remaining = (coreText.slice(0, matchStart) + ' ' + coreText.slice(matchEnd)).trim()
  return { amountMinor: minor, sign: firstSign, remaining }
}

export function parseNoteBulkImport(
  rawText: string,
  categories: Category[],
  accounts: Account[],
  learnedRules: KeywordRule[] = [],
  history: Transaction[] = [],
  defaultCurrency = 'VND',
  now: Date = new Date()
): NoteBulkParseResult {
  if (!rawText.trim()) {
    return { entries: [], skippedLines: [], dominantCurrency: defaultCurrency, detectedDateCount: 0 }
  }

  const lines = rawText.replace(/\r\n/g, '\n').replace(/\r/g, '\n').split('\n')
  const dominantCurrency = detectDominantCurrency(lines, defaultCurrency)
  const activeAccounts = accounts.filter((a) => !a.isArchived && !a.isDeleted)

  const existingSigs = new Set<string>()
  for (const tx of history) {
    if (tx.isDeleted) continue
    existingSigs.add(
      `${localDateKey(tx.transactionTimeMillis)}|${tx.amount}|${tx.currencyCode.toUpperCase()}|${normalizeVietnamese(tx.note ?? '')}`
    )
  }
  const batchSigs = new Set<string>()

  let activeDate = new Date(now.getFullYear(), now.getMonth(), now.getDate(), 12, 0, 0, 0)
  const seenDates = new Set<string>()
  const perDateSeq = new Map<string, number>()
  const entries: NoteImportEntry[] = []
  const skippedLines: NoteSkippedLine[] = []
  let nextId = 1

  const bulletRe = /^\s*(?:[•*–—]|-(?=\s+\D)|\d+[.)]\s+)\s*/
  const parenRe = /\([^)]*\)/g

  for (let i = 0; i < lines.length; i++) {
    const lineNumber = i + 1
    const trimmed = lines[i].trim()
    if (!trimmed) continue

    const headerDate = tryParseDateHeader(trimmed, now)
    if (headerDate) {
      activeDate = headerDate
      seenDates.add(localDateKey(headerDate.getTime()))
      continue
    }

    const withoutBullet = trimmed.replace(bulletRe, '').trim()
    if (!withoutBullet) continue

    // Extract inline date (ISO or d/M with / or -)
    let lineDate = new Date(activeDate.getTime())
    let withoutInlineDate = withoutBullet
    const isoInline = /\b(\d{4})-(\d{1,2})-(\d{1,2})\b/.exec(withoutInlineDate)
    if (isoInline) {
      const y = Number.parseInt(isoInline[1], 10)
      const m = Number.parseInt(isoInline[2], 10)
      const d = Number.parseInt(isoInline[3], 10)
      const dt = new Date(y, m - 1, d, 12, 0, 0, 0)
      if (dt.getMonth() === m - 1 && dt.getDate() === d) {
        lineDate = dt
        withoutInlineDate = (withoutInlineDate.slice(0, isoInline.index) + ' ' + withoutInlineDate.slice(isoInline.index + isoInline[0].length)).trim()
      }
    } else {
      const dmyInline = /\b(\d{1,2})[/-](\d{1,2})(?:[/-](\d{2,4}))?\b/.exec(withoutInlineDate)
      if (dmyInline) {
        const d = Number.parseInt(dmyInline[1], 10)
        const m = Number.parseInt(dmyInline[2], 10)
        const yRaw = dmyInline[3] ? Number.parseInt(dmyInline[3], 10) : now.getFullYear()
        const y = yRaw < 100 ? 2000 + yRaw : yRaw
        if (m >= 1 && m <= 12 && d >= 1 && d <= 31) {
          const dt = new Date(y, m - 1, d, 12, 0, 0, 0)
          if (dt.getMonth() === m - 1 && dt.getDate() === d) {
            lineDate = dt
            withoutInlineDate = (withoutInlineDate.slice(0, dmyInline.index) + ' ' + withoutInlineDate.slice(dmyInline.index + dmyInline[0].length)).trim()
          }
        }
      }
    }

    const dateIso = localDateKey(lineDate.getTime())
    seenDates.add(dateIso)

    const parenNotes = (withoutInlineDate.match(parenRe) ?? [])
      .map((p) => {
        const inner = p.slice(1, -1).replace(/\s+/g, ' ').trim()
        return inner ? `(${inner})` : ''
      })
      .filter(Boolean)
    const coreText = withoutInlineDate.replace(parenRe, ' ').replace(/\s+/g, ' ').trim()

    if (!coreText) {
      skippedLines.push({ lineNumber, rawLine: trimmed })
      continue
    }

    const seq = perDateSeq.get(dateIso) ?? 0
    const lineDateTime = new Date(lineDate.getFullYear(), lineDate.getMonth(), lineDate.getDate(), 12, seq % 60, 0, 0)
    if (seq >= 60) {
      lineDateTime.setMinutes(seq % 600)
    }

    const quick = parseQuickAdd(coreText, categories, activeAccounts, learnedRules, 'QUICK_TEXT', lineDateTime)
    let amountMinor: number
    let currencyCode: string
    let type: TransactionType
    let coreNote: string
    let suggestedCategory: Category | null
    let suggestedAccount: Account | null

    if (quick.amount && quick.amount > 0) {
      amountMinor = quick.amount
      currencyCode = quick.currencyCode
      type = quick.type === 'TRANSFER' ? 'EXPENSE' : quick.type
      coreNote = quick.note
      suggestedCategory = quick.suggestedCategory
      suggestedAccount = quick.suggestedAccount
    } else {
      const fb = tryExtractUnitlessAmount(coreText, dominantCurrency)
      if (!fb) {
        skippedLines.push({ lineNumber, rawLine: trimmed })
        continue
      }
      amountMinor = fb.amountMinor
      currencyCode = dominantCurrency
      type = fb.sign === '+' ? 'INCOME' : fb.sign === '-' ? 'EXPENSE' : quick.type === 'TRANSFER' ? 'EXPENSE' : quick.type
      coreNote = cleanNoteText(fb.remaining) || cleanNoteText(coreText)
      suggestedCategory = predictCategory(
        normalizeVietnamese(fb.remaining || coreText),
        type === 'INCOME' ? 'INCOME' : 'EXPENSE',
        categories,
        learnedRules
      )
      suggestedAccount =
        activeAccounts.find((a) => a.currencyCode.toUpperCase() === currencyCode.toUpperCase()) ??
        quick.suggestedAccount ??
        activeAccounts[0] ??
        null
    }

    perDateSeq.set(dateIso, seq + 1)

    const finalNote = [cleanNoteText(coreNote), ...parenNotes].filter(Boolean).join(' ') || suggestedCategory?.name || trimmed
    const sig = `${dateIso}|${amountMinor}|${currencyCode.toUpperCase()}|${normalizeVietnamese(finalNote)}`
    const isPossibleDuplicate = existingSigs.has(sig) || batchSigs.has(sig)
    batchSigs.add(sig)

    const dd = String(lineDate.getDate()).padStart(2, '0')
    const mm = String(lineDate.getMonth() + 1).padStart(2, '0')

    entries.push({
      id: nextId++,
      lineNumber,
      rawLine: trimmed,
      dateIso,
      dateDisplay: `${dd}/${mm}/${lineDate.getFullYear()}`,
      transactionTimeMillis: lineDateTime.getTime(),
      type,
      amountMinor,
      currencyCode,
      note: finalNote,
      suggestedCategory,
      suggestedAccount,
      isPossibleDuplicate,
    })
  }

  return {
    entries,
    skippedLines,
    dominantCurrency,
    detectedDateCount: seenDates.size,
  }
}
