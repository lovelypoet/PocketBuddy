import { describe, expect, it } from 'vitest'
import { parseNoteBulkImport, parseQuickAdd } from './parsers'
import { createDefaultAccounts, createDefaultCategories } from './seed'
import type { Account } from './types'

describe('PocketBuddy Web parsers', () => {
  const categories = createDefaultCategories()
  const accounts: Account[] = [
    ...createDefaultAccounts('VND'),
    {
      ...createDefaultAccounts('EUR')[0],
      id: '22222222-2222-4222-8222-222222222222',
      name: 'BNP Paribas',
      type: 'BANK',
      currencyCode: 'EUR',
    },
  ]

  it('parses the full 31-entry EUR note sample accurately with duplicate flagging', () => {
    const sample = `
29/10/2026
Tiền điện thoại: 12.99€
Tiền đi chợ first week: 24eu
Mua máy sấy: 10eu
Đi chợ week 2: 5eu
Mua máy sấy: 10eu
Gửi tem: 1.25eu
Tiền nhà: 405eu
Mua trứng: 5.07eu
Mũ: 3.99eu
Tiền đi chợ: 13eu + 4.9eu
Đăng kí distribution: 6eu
Mua quà cho mẹ: 8eu
Kebab: 9eu
Mua thuốc cho mng: 72eu
29/9/2026
Tiền điện thoại: 13eu
3/10/2026
Đi chợ tuần 1: 20eu
7/10/2026
Mua chảo: 6.4€
8/10/2026
Đi chợ tuần 2: 27eu (Có 2 ce + Hùng nợ 27)
10/10/2026
Thùy nợ 33eu
Tiền nhà: 450eu
15/10/2026
Đi chợ tuần 3: 10eu
21/10/2026
Đi ăn trưa: 1eu
22/10/2026
Mua điện thoại cho Leonel: 14eu
23/10/2026
Đi chợ tuần 4: 18.9( Hùng nợ 18.9)
Ngy tôi nợ: 22.8eu
Mua áo 46eu
Mua đồ cho ngy 7eu
Đóng quỹ bóng đá 18eu
27/10/2026
Ăn tacos: 5eu
Reserve phòng: 70eu
Bảo hiểm nhà: 21eu
`.trim()

    const result = parseNoteBulkImport(
      sample,
      categories,
      accounts,
      [],
      [],
      'VND',
      new Date(2026, 11, 9, 11, 0)
    )

    expect(result.dominantCurrency).toBe('EUR')
    expect(result.detectedDateCount).toBe(11)
    expect(result.skippedLines).toHaveLength(0)
    expect(result.entries).toHaveLength(31)
    expect(result.entries.every((e) => e.currencyCode === 'EUR' && e.type === 'EXPENSE')).toBe(true)

    // Duplicate detection on 2nd "Mua máy sấy: 10eu"
    expect(result.entries[2].isPossibleDuplicate).toBe(false)
    expect(result.entries[4].isPossibleDuplicate).toBe(true)

    // Sum expression "13eu + 4.9eu" stays EXPENSE = 1790 cents
    expect(result.entries[9].amountMinor).toBe(1790)
    expect(result.entries[9].type).toBe('EXPENSE')
    expect(result.entries[9].suggestedCategory?.name).toBe('Ăn uống')

    // Parenthetical preservation & unitless decimal
    expect(result.entries[17].amountMinor).toBe(2700)
    expect(result.entries[17].note).toBe('Đi chợ tuần 2 (Có 2 ce + Hùng nợ 27)')
    expect(result.entries[23].amountMinor).toBe(1890)
    expect(result.entries[23].note).toBe('Đi chợ tuần 4 (Hùng nợ 18.9)')

    // Exact total: 1373.30 EUR = 137330 cents
    expect(result.entries.reduce((sum, e) => sum + e.amountMinor, 0)).toBe(137330)
  })

  it('parses quick-add VND & EUR inputs correctly', () => {
    const pho = parseQuickAdd('Phở bò 55k', categories, accounts)
    expect(pho.amount).toBe(55000)
    expect(pho.currencyCode).toBe('VND')
    expect(pho.type).toBe('EXPENSE')
    expect(pho.suggestedCategory?.name).toBe('Ăn uống')

    const salary = parseQuickAdd('+ lương làm thêm 2tr5', categories, accounts)
    expect(salary.amount).toBe(2500000)
    expect(salary.type).toBe('INCOME')
    expect(salary.suggestedCategory?.name).toBe('Lương')
  })
})
