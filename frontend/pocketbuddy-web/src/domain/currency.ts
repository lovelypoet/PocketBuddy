export interface CurrencySpec {
  code: string
  symbol: string
  nameVi: string
  nameEn: string
  minorFactor: number
  defaultRateToVnd: number
}

export const SUPPORTED_CURRENCIES: CurrencySpec[] = [
  { code: 'VND', symbol: 'đ', nameVi: 'Việt Nam Đồng', nameEn: 'Vietnamese Dong', minorFactor: 1, defaultRateToVnd: 1 },
  { code: 'EUR', symbol: '€', nameVi: 'Euro', nameEn: 'Euro', minorFactor: 100, defaultRateToVnd: 27500 },
  { code: 'USD', symbol: '$', nameVi: 'Đô la Mỹ', nameEn: 'US Dollar', minorFactor: 100, defaultRateToVnd: 25400 },
  { code: 'GBP', symbol: '£', nameVi: 'Bảng Anh', nameEn: 'British Pound', minorFactor: 100, defaultRateToVnd: 32200 },
  { code: 'JPY', symbol: '¥', nameVi: 'Yên Nhật', nameEn: 'Japanese Yen', minorFactor: 1, defaultRateToVnd: 170 },
]

export const DEFAULT_RATES_TO_VND: Record<string, number> = Object.fromEntries(
  SUPPORTED_CURRENCIES.map((c) => [c.code, c.defaultRateToVnd])
)

export function getCurrencySpec(code?: string | null): CurrencySpec {
  const upper = (code || 'VND').toUpperCase()
  return SUPPORTED_CURRENCIES.find((c) => c.code === upper) ?? SUPPORTED_CURRENCIES[0]
}

export function convertMinorAmount(
  amountMinor: number,
  fromCode: string,
  toCode: string,
  ratesToVnd: Record<string, number> = DEFAULT_RATES_TO_VND
): number {
  const src = getCurrencySpec(fromCode)
  const dst = getCurrencySpec(toCode)
  if (src.code === dst.code) return amountMinor

  const fromRate = ratesToVnd[src.code] ?? src.defaultRateToVnd
  const toRate = ratesToVnd[dst.code] ?? dst.defaultRateToVnd
  if (!toRate || toRate <= 0) return amountMinor

  const majorSource = amountMinor / src.minorFactor
  const vndValue = majorSource * fromRate
  const majorDest = vndValue / toRate
  return Math.round(majorDest * dst.minorFactor)
}

export function formatMoney(amountMinor: number, currencyCode: string = 'VND', showSign = false): string {
  const spec = getCurrencySpec(currencyCode)
  const isNeg = amountMinor < 0
  const absMinor = Math.abs(amountMinor)
  const sign = isNeg ? '-' : showSign && amountMinor > 0 ? '+' : ''

  if (spec.minorFactor === 1) {
    const formatted = Math.round(absMinor).toLocaleString('vi-VN')
    if (spec.code === 'JPY') return `${sign}¥${formatted}`
    return `${sign}${formatted}đ`
  }

  const major = absMinor / spec.minorFactor
  const formatted = major.toLocaleString('vi-VN', {
    minimumFractionDigits: major % 1 === 0 ? 0 : 2,
    maximumFractionDigits: 2,
  })
  if (spec.code === 'EUR') return `${sign}${formatted}€`
  if (spec.code === 'USD') return `${sign}$${formatted}`
  if (spec.code === 'GBP') return `${sign}£${formatted}`
  return `${sign}${formatted} ${spec.code}`
}

export function parseMajorInputToMinor(raw: string, currencyCode: string): number {
  const spec = getCurrencySpec(currencyCode)
  const cleaned = raw.trim().replace(/\s+/g, '')
  if (!cleaned) return 0
  if (spec.minorFactor === 1) {
    const digits = cleaned.replace(/[.,]/g, '')
    const parsed = Number.parseInt(digits, 10)
    return Number.isFinite(parsed) ? parsed : 0
  }
  const normalized = cleaned.includes(',') && !cleaned.includes('.')
    ? cleaned.replace(',', '.')
    : cleaned.replace(/,/g, '')
  const parsed = Number.parseFloat(normalized)
  return Number.isFinite(parsed) ? Math.round(parsed * spec.minorFactor) : 0
}

export function formatMinorForInput(amountMinor: number, currencyCode: string): string {
  const spec = getCurrencySpec(currencyCode)
  if (!amountMinor) return ''
  if (spec.minorFactor === 1) return String(Math.round(amountMinor))
  const major = amountMinor / spec.minorFactor
  return major % 1 === 0 ? String(major) : major.toFixed(2)
}

export function normalizeVietnamese(input: string): string {
  return input
    .toLowerCase()
    .replace(/đ/g, 'd')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/\s+/g, ' ')
    .trim()
}

export function yearMonthKey(date: Date): string {
  const y = date.getFullYear()
  const m = String(date.getMonth() + 1).padStart(2, '0')
  return `${y}-${m}`
}

export function localDateKey(millis: number): string {
  const d = new Date(millis)
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${y}-${m}-${day}`
}

export function formatShortDate(millis: number, lang: 'vi' | 'en'): string {
  const d = new Date(millis)
  const now = new Date()
  const todayKey = localDateKey(now.getTime())
  const yesterday = new Date(now)
  yesterday.setDate(now.getDate() - 1)
  const yesterdayKey = localDateKey(yesterday.getTime())
  const key = localDateKey(millis)
  if (key === todayKey) return lang === 'vi' ? 'Hôm nay' : 'Today'
  if (key === yesterdayKey) return lang === 'vi' ? 'Hôm qua' : 'Yesterday'
  const dd = String(d.getDate()).padStart(2, '0')
  const mm = String(d.getMonth() + 1).padStart(2, '0')
  return `${dd}/${mm}/${d.getFullYear()}`
}

export function formatTimeHm(millis: number): string {
  const d = new Date(millis)
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}

export function argbLongToCssHex(colorHex: number): string {
  const rgb = colorHex & 0xffffff
  return `#${rgb.toString(16).padStart(6, '0')}`
}

export async function fetchLatestRatesToVnd(): Promise<Record<string, number> | null> {
  try {
    const res = await fetch('https://open.er-api.com/v6/latest/VND')
    if (!res.ok) return null
    const data = (await res.json()) as { rates?: Record<string, number> }
    const rates = data.rates
    if (!rates) return null
    const out: Record<string, number> = { VND: 1 }
    for (const code of ['EUR', 'USD', 'GBP', 'JPY']) {
      const perVnd = rates[code]
      if (perVnd && perVnd > 0) {
        out[code] = Math.round((1 / perVnd) * 100) / 100
      }
    }
    return Object.keys(out).length > 1 ? out : null
  } catch {
    return null
  }
}
