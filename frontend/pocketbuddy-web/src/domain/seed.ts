import type { Account, AppLanguage, Category } from './types'
import { normalizeVietnamese } from './currency'

export function newUuid(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0
    const v = c === 'x' ? r : (r & 0x3) | 0x8
    return v.toString(16)
  })
}

export function createDefaultAccounts(baseCurrency = 'VND'): Account[] {
  const now = Date.now()
  const iso = new Date(now).toISOString()
  return [
    {
      id: newUuid(),
      name: 'Tiền mặt',
      type: 'CASH',
      initialBalance: 0,
      currencyCode: baseCurrency,
      iconKey: 'payments',
      colorHex: 0xff2e7d32,
      linkedPackageName: null,
      isArchived: false,
      createdAt: now,
      updatedAt: iso,
      updatedAtMillis: now,
      isDeleted: false,
    },
  ]
}

export function createDefaultCategories(): Category[] {
  const now = Date.now()
  const iso = new Date(now).toISOString()
  const defs: Array<{ name: string; type: 'EXPENSE' | 'INCOME'; iconKey: string; colorHex: number; sortOrder: number }> = [
    { name: 'Ăn uống', type: 'EXPENSE', iconKey: 'restaurant', colorHex: 0xffe65100, sortOrder: 1 },
    { name: 'Cà phê & Đồ uống', type: 'EXPENSE', iconKey: 'local_cafe', colorHex: 0xff6d4c41, sortOrder: 2 },
    { name: 'Di chuyển', type: 'EXPENSE', iconKey: 'directions_car', colorHex: 0xff0277bd, sortOrder: 3 },
    { name: 'Mua sắm', type: 'EXPENSE', iconKey: 'shopping_bag', colorHex: 0xffad1457, sortOrder: 4 },
    { name: 'Nhà ở & Hóa đơn', type: 'EXPENSE', iconKey: 'home', colorHex: 0xff4527a0, sortOrder: 5 },
    { name: 'Giải trí', type: 'EXPENSE', iconKey: 'movie', colorHex: 0xffc62828, sortOrder: 6 },
    { name: 'Sức khỏe', type: 'EXPENSE', iconKey: 'medical_services', colorHex: 0xff00838f, sortOrder: 7 },
    { name: 'Giáo dục', type: 'EXPENSE', iconKey: 'school', colorHex: 0xff283593, sortOrder: 8 },
    { name: 'Quà tặng & Hiếu hỉ', type: 'EXPENSE', iconKey: 'card_giftcard', colorHex: 0xffd81b60, sortOrder: 9 },
    { name: 'Chi khác', type: 'EXPENSE', iconKey: 'more_horiz', colorHex: 0xff546e7a, sortOrder: 10 },
    { name: 'Lương', type: 'INCOME', iconKey: 'work', colorHex: 0xff2e7d32, sortOrder: 11 },
    { name: 'Thưởng', type: 'INCOME', iconKey: 'emoji_events', colorHex: 0xfff9a825, sortOrder: 12 },
    { name: 'Đầu tư & Lãi', type: 'INCOME', iconKey: 'trending_up', colorHex: 0xff00695c, sortOrder: 13 },
    { name: 'Hoàn tiền & Quà', type: 'INCOME', iconKey: 'redeem', colorHex: 0xff7b1fa2, sortOrder: 14 },
    { name: 'Thu khác', type: 'INCOME', iconKey: 'attach_money', colorHex: 0xff37474f, sortOrder: 15 },
  ]
  return defs.map((d) => ({
    id: newUuid(),
    name: d.name,
    type: d.type,
    iconKey: d.iconKey,
    colorHex: d.colorHex,
    isDefault: true,
    sortOrder: d.sortOrder,
    updatedAt: iso,
    updatedAtMillis: now,
    isDeleted: false,
  }))
}

const CATEGORY_EN_MAP: Record<string, string> = {
  'an uong': 'Food & Dining',
  'ca phe & do uong': 'Coffee & Drinks',
  'di chuyen': 'Transport',
  'mua sam': 'Shopping',
  'nha o & hoa don': 'Housing & Bills',
  'giai tri': 'Entertainment',
  'suc khoe': 'Health',
  'giao duc': 'Education',
  'qua tang & hieu hi': 'Gifts',
  'chi khac': 'Other Expense',
  luong: 'Salary',
  thuong: 'Bonus',
  'dau tu & lai': 'Investments',
  'hoan tien & qua': 'Refunds & Gifts',
  'thu khac': 'Other Income',
}

export function localizedCategoryName(name: string, lang: AppLanguage): string {
  if (lang === 'vi') return name
  return CATEGORY_EN_MAP[normalizeVietnamese(name)] ?? name
}

export function localizedWalletName(name: string, lang: AppLanguage): string {
  const norm = normalizeVietnamese(name)
  if (lang === 'en' && norm === 'tien mat') return 'Cash'
  if (lang === 'vi' && norm === 'cash') return 'Tiền mặt'
  return name
}

export const SELECTABLE_WALLET_COLORS = [
  0xff1f4e3d,
  0xff1565c0,
  0xffad1457,
  0xffe65100,
  0xff4527a0,
  0xff00695c,
  0xff37474f,
]
