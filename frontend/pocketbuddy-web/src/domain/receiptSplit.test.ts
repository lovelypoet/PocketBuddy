import { describe, expect, it } from 'vitest'
import {
  buildSplitTransactionItems,
  calculateReceiptSplit,
  fromParsedReceiptItems,
  itemLineTotalMinor,
  type EditableReceiptItem,
} from './receiptSplit'

describe('Web ReceiptSplitCalculator (edit qty + even/itemized split + debt memo)', () => {
  it('unpacks 2x quantity prefix and updates bill total when editing quantity', () => {
    const editable = fromParsedReceiptItems([
      { name: 'Sữa tươi 1L', unitPriceMinor: 36_000, quantity: 1 },
      { name: '2× Bánh mì sandwich', unitPriceMinor: 38_000, quantity: 1 },
    ])
    expect(editable[1].name).toBe('Bánh mì sandwich')
    expect(editable[1].quantity).toBe(2)
    expect(editable[1].unitPriceMinor).toBe(19_000)
    expect(itemLineTotalMinor(editable[1])).toBe(38_000)

    const decremented = editable.map((it, idx) => (idx === 1 ? { ...it, quantity: 1 } : it))
    const summary = calculateReceiptSplit({
      items: decremented,
      baseBillTotalMinor: 74_000,
      initialItemsSumMinor: 74_000,
      mode: 'EVEN',
      groupSize: 1,
      saveMode: 'MY_SHARE_ONLY',
      currencyCode: 'VND',
      language: 'vi',
    })
    expect(summary.billTotalMinor).toBe(55_000)
    expect(summary.isSplitActive).toBe(false)
    expect(summary.generatedNote).toBeNull()
  })

  it('splits evenly across 3 people with My Share vs I Paid Full Bill debt memo', () => {
    const items: EditableReceiptItem[] = [
      { id: '1', name: 'Pizza', unitPriceMinor: 1_800, quantity: 1, included: true, sharedBy: 1 },
      { id: '2', name: 'Pasta', unitPriceMinor: 1_200, quantity: 1, included: true, sharedBy: 1 },
    ]
    const mine = calculateReceiptSplit({
      items,
      baseBillTotalMinor: 3_000,
      initialItemsSumMinor: 3_000,
      mode: 'EVEN',
      groupSize: 3,
      saveMode: 'MY_SHARE_ONLY',
      currencyCode: 'EUR',
      language: 'vi',
    })
    expect(mine.myShareMinor).toBe(1_000)
    expect(mine.othersOweMinor).toBe(2_000)
    expect(mine.finalSaveAmountMinor).toBe(1_000)
    expect(mine.generatedNote).toContain('chia 3 người')

    const full = calculateReceiptSplit({
      items,
      baseBillTotalMinor: 3_000,
      initialItemsSumMinor: 3_000,
      mode: 'EVEN',
      groupSize: 3,
      saveMode: 'I_PAID_FULL_BILL',
      currencyCode: 'EUR',
      language: 'vi',
    })
    expect(full.finalSaveAmountMinor).toBe(3_000)
    expect(full.generatedNote).toContain('Trả hộ cả bill')
    expect(full.generatedNote).toContain('Nhóm nợ')
  })

  it('computes itemized split with unticked items and per-item division on Italian receipt', () => {
    const items: EditableReceiptItem[] = [
      { id: '1', name: 'Dầu ô-liu', unitPriceMinor: 650, quantity: 1, included: true, sharedBy: 2 },
      { id: '2', name: 'Nước suối', unitPriceMinor: 145, quantity: 1, included: true, sharedBy: 1 },
      { id: '3', name: 'Prosciutto', unitPriceMinor: 420, quantity: 1, included: false, sharedBy: 1 },
      { id: '4', name: 'Mì Ý Barilla', unitPriceMinor: 220, quantity: 1, included: true, sharedBy: 2 },
    ]
    const summary = calculateReceiptSplit({
      items,
      baseBillTotalMinor: 1_435,
      initialItemsSumMinor: 1_435,
      mode: 'ITEMIZED',
      groupSize: 2,
      saveMode: 'MY_SHARE_ONLY',
      currencyCode: 'EUR',
      language: 'vi',
    })
    expect(summary.billTotalMinor).toBe(1_435)
    expect(summary.myShareMinor).toBe(580)
    expect(summary.othersOweMinor).toBe(855)
    expect(summary.finalSaveAmountMinor).toBe(580)

    const built = buildSplitTransactionItems({
      items,
      summary,
      mode: 'ITEMIZED',
      saveMode: 'MY_SHARE_ONLY',
      groupSize: 2,
    })
    expect(built).toHaveLength(3)
    expect(built[0].name).toBe('Dầu ô-liu (÷2)')
    expect(built[0].amountMinor).toBe(325)
  })

  it('allocates proportional tax in itemized split and handles total-only receipts', () => {
    const items: EditableReceiptItem[] = [
      { id: '1', name: 'Latte', unitPriceMinor: 500, quantity: 1, included: true, sharedBy: 1 },
      { id: '2', name: 'Croissant', unitPriceMinor: 500, quantity: 1, included: false, sharedBy: 1 },
    ]
    const taxRes = calculateReceiptSplit({
      items,
      baseBillTotalMinor: 1_088,
      initialItemsSumMinor: 1_000,
      mode: 'ITEMIZED',
      groupSize: 2,
      saveMode: 'MY_SHARE_ONLY',
      currencyCode: 'USD',
      language: 'en',
    })
    expect(taxRes.myShareMinor).toBe(544)
    expect(taxRes.othersOweMinor).toBe(544)

    const totalOnly = calculateReceiptSplit({
      items: [],
      baseBillTotalMinor: 200_000,
      initialItemsSumMinor: 0,
      mode: 'EVEN',
      groupSize: 4,
      saveMode: 'I_PAID_FULL_BILL',
      currencyCode: 'VND',
      language: 'vi',
    })
    expect(totalOnly.myShareMinor).toBe(50_000)
    expect(totalOnly.othersOweMinor).toBe(150_000)
    expect(totalOnly.finalSaveAmountMinor).toBe(200_000)
  })
})
