import { describe, expect, it } from 'vitest'
import {
  parseReceiptOcrLines,
  SAMPLE_CARREFOUR_EUR,
  SAMPLE_ESSELUNGA_IT,
  SAMPLE_WINMART_VND,
  translateItemsWithOfflineGlossary,
  type OcrTextLine,
} from './receiptParser'
import { createDefaultAccounts, createDefaultCategories } from './seed'

const categories = createDefaultCategories()
const accounts = [
  ...createDefaultAccounts('VND'),
  {
    id: 'acc-eur',
    name: 'BNP Paribas',
    type: 'BANK' as const,
    currencyCode: 'EUR',
    initialBalance: 0,
    iconKey: 'bank',
    colorHex: 0x163c2e,
    linkedPackageName: null,
    isArchived: false,
    createdAt: Date.now(),
    updatedAt: new Date().toISOString(),
    updatedAtMillis: Date.now(),
    isDeleted: false,
  },
]

describe('Web Client-Side ReceiptOcrParser (0đ, VI/EN/FR/IT/DE/ES)', () => {
  it('parses Vietnamese WinMart receipt and ignores cash tendered & change', () => {
    const res = parseReceiptOcrLines(SAMPLE_WINMART_VND, categories, accounts)
    expect(res.currencyCode).toBe('VND')
    expect(res.totalAmountMinor).toBe(185_000)
    expect(res.totalMethod).toBe('KEYWORD_MATCH')
    expect(res.items).toHaveLength(4)
    expect(res.transactionDate).toBe('2026-12-08')
  })

  it('parses French Carrefour EUR receipt and matches EUR wallet', () => {
    const res = parseReceiptOcrLines(SAMPLE_CARREFOUR_EUR, categories, accounts)
    expect(res.currencyCode).toBe('EUR')
    expect(res.totalAmountMinor).toBe(1_100)
    expect(res.suggestedAccountId).toBe('acc-eur')
    expect(res.items).toHaveLength(4)
  })

  it('parses Italian Esselunga receipt without CONTANTI beating TOTALE COMPLESSIVO or IVA filtering OLIVA', () => {
    const res = parseReceiptOcrLines(SAMPLE_ESSELUNGA_IT, categories, accounts)
    expect(res.currencyCode).toBe('EUR')
    expect(res.detectedLanguage).toBe('it')
    expect(res.totalAmountMinor).toBe(1_435)
    expect(res.totalMethod).toBe('KEYWORD_MATCH')
    expect(res.items).toHaveLength(4)
    expect(res.items[0].name.toLowerCase()).toContain('oliva')

    const translated = translateItemsWithOfflineGlossary(res.items, 'vi')
    expect(translated.translatedCount).toBe(4)
    expect(translated.items[0].name).toBe('Dầu ô-liu nguyên chất')
    expect(translated.items[0].originalName).toContain('Oliva')
  })

  it('uses Tier 3 Smart Max-Amount when TOTAL label is smudged while excluding CONTANTI & RESTO', () => {
    const blurry: OcrTextLine[] = [
      { text: 'TRATTORIA ROMA', left: 140, top: 30, right: 580, bottom: 68 },
      { text: '09/12/2026 20:10', left: 40, top: 82, right: 340, bottom: 108 },
      { text: 'Espresso', left: 40, top: 140, right: 260, bottom: 168 },
      { text: '2,50 €', left: 620, top: 142, right: 740, bottom: 170 },
      { text: 'T0T#L', left: 40, top: 260, right: 210, bottom: 304 },
      { text: '14,35 €', left: 570, top: 262, right: 740, bottom: 306 },
      { text: 'CONTANTI', left: 40, top: 326, right: 240, bottom: 354 },
      { text: '20,00 €', left: 600, top: 328, right: 740, bottom: 356 },
      { text: 'RESTO', left: 40, top: 370, right: 200, bottom: 398 },
      { text: '5,65 €', left: 620, top: 372, right: 740, bottom: 400 },
    ]
    const res = parseReceiptOcrLines(blurry, categories, accounts)
    expect(res.currencyCode).toBe('EUR')
    expect(res.totalAmountMinor).toBe(1_435)
    expect(res.totalMethod).toBe('SMART_MAX_AMOUNT')
  })
})
