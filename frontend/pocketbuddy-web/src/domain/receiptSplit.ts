import { formatMoney } from './currency'
import type { ParsedReceiptItem } from './receiptParser'
import type { AppLanguage } from './types'

export type ReceiptSplitMode = 'EVEN' | 'ITEMIZED'
export type ReceiptSplitSaveMode = 'MY_SHARE_ONLY' | 'I_PAID_FULL_BILL'

export interface EditableReceiptItem {
  id: string
  name: string
  originalName?: string
  unitPriceMinor: number
  quantity: number
  included: boolean
  sharedBy: number
}

export interface ReceiptSplitSummary {
  billTotalMinor: number
  myShareMinor: number
  othersOweMinor: number
  finalSaveAmountMinor: number
  isSplitActive: boolean
  generatedNote: string | null
}

const LEADING_QTY_REGEX = /^(\d{1,2})\s*[×xX]\s+(.+)$/

export function clampQuantity(qty: number): number {
  return Math.max(1, Math.min(99, Math.round(qty)))
}

export function clampGroup(n: number): number {
  return Math.max(1, Math.min(20, Math.round(n)))
}

export function itemLineTotalMinor(item: EditableReceiptItem): number {
  return Math.max(0, Math.round(item.unitPriceMinor)) * clampQuantity(item.quantity)
}

export function itemMyShareMinor(item: EditableReceiptItem): number {
  if (!item.included) return 0
  return Math.round(itemLineTotalMinor(item) / clampGroup(item.sharedBy))
}

export function fromParsedReceiptItems(items: ParsedReceiptItem[]): EditableReceiptItem[] {
  return items.map((item, idx) => {
    const match = item.quantity === 1 ? LEADING_QTY_REGEX.exec(item.name.trim()) : null
    const unpackedQty = match ? Number(match[1]) : null
    if (unpackedQty && unpackedQty >= 2 && unpackedQty <= 99) {
      return {
        id: `item_${idx + 1}`,
        name: match![2].trim(),
        originalName: item.originalName,
        unitPriceMinor: Math.round(item.unitPriceMinor / unpackedQty),
        quantity: unpackedQty,
        included: true,
        sharedBy: 1,
      }
    }
    return {
      id: `item_${idx + 1}`,
      name: item.name,
      originalName: item.originalName,
      unitPriceMinor: item.unitPriceMinor,
      quantity: clampQuantity(item.quantity || 1),
      included: true,
      sharedBy: 1,
    }
  })
}

export function calculateReceiptSplit(params: {
  items: EditableReceiptItem[]
  baseBillTotalMinor: number | null
  initialItemsSumMinor: number
  mode: ReceiptSplitMode
  groupSize: number
  saveMode: ReceiptSplitSaveMode
  currencyCode: string
  language: AppLanguage
}): ReceiptSplitSummary {
  const {
    items,
    baseBillTotalMinor,
    initialItemsSumMinor,
    mode,
    saveMode,
    currencyCode,
    language,
  } = params
  const safeGroup = clampGroup(params.groupSize)
  const currentItemsSum = items.reduce((sum, it) => sum + itemLineTotalMinor(it), 0)

  const extraFeeMinor =
    items.length > 0 &&
    baseBillTotalMinor !== null &&
    initialItemsSumMinor > 0 &&
    baseBillTotalMinor > initialItemsSumMinor
      ? baseBillTotalMinor - initialItemsSumMinor
      : 0

  const billTotalMinor =
    items.length > 0
      ? currentItemsSum + extraFeeMinor
      : baseBillTotalMinor !== null && baseBillTotalMinor > 0
        ? baseBillTotalMinor
        : 0

  let myShareMinor = 0
  if (billTotalMinor > 0) {
    if (mode === 'EVEN' || items.length === 0) {
      myShareMinor = safeGroup <= 1 ? billTotalMinor : Math.round(billTotalMinor / safeGroup)
    } else {
      const myItemsMinor = items.reduce((sum, it) => sum + itemMyShareMinor(it), 0)
      const proportionalExtra =
        extraFeeMinor > 0 && currentItemsSum > 0
          ? Math.round(extraFeeMinor * (myItemsMinor / currentItemsSum))
          : 0
      myShareMinor = Math.max(0, Math.min(billTotalMinor, myItemsMinor + proportionalExtra))
    }
  }

  const othersOweMinor = Math.max(0, billTotalMinor - myShareMinor)
  const isSplitActive =
    mode === 'EVEN'
      ? safeGroup > 1 && billTotalMinor > 0
      : billTotalMinor > 0 && (othersOweMinor > 0 || items.some((it) => !it.included || clampGroup(it.sharedBy) > 1))

  const finalSaveAmountMinor =
    !isSplitActive || saveMode === 'I_PAID_FULL_BILL' ? billTotalMinor : myShareMinor

  let generatedNote: string | null = null
  if (isSplitActive) {
    const billFmt = formatMoney(billTotalMinor, currencyCode)
    const mineFmt = formatMoney(myShareMinor, currencyCode)
    const oweFmt = formatMoney(othersOweMinor, currencyCode)
    if (saveMode === 'MY_SHARE_ONLY') {
      if (mode === 'EVEN') {
        generatedNote =
          language === 'vi'
            ? `Phần tôi (chia ${safeGroup} người · tổng bill ${billFmt})`
            : `My share (split ${safeGroup} ways · bill ${billFmt})`
      } else {
        generatedNote =
          language === 'vi'
            ? `Phần tôi ${mineFmt} / tổng bill ${billFmt}`
            : `My share ${mineFmt} / bill ${billFmt}`
      }
    } else if (mode === 'EVEN') {
      generatedNote =
        language === 'vi'
          ? `Trả hộ cả bill (chia ${safeGroup} · Phần tôi ${mineFmt} · Nhóm nợ ${oweFmt})`
          : `Paid full bill (split ${safeGroup} · My share ${mineFmt} · Group owes ${oweFmt})`
    } else {
      generatedNote =
        language === 'vi'
          ? `Trả hộ cả bill (Phần tôi ${mineFmt} · Nhóm nợ ${oweFmt})`
          : `Paid full bill (My share ${mineFmt} · Group owes ${oweFmt})`
    }
  }

  return {
    billTotalMinor,
    myShareMinor,
    othersOweMinor,
    finalSaveAmountMinor,
    isSplitActive,
    generatedNote,
  }
}

export function buildSplitTransactionItems(params: {
  items: EditableReceiptItem[]
  summary: ReceiptSplitSummary
  mode: ReceiptSplitMode
  saveMode: ReceiptSplitSaveMode
  groupSize: number
}): Array<{ name: string; amountMinor: number }> {
  const { items, summary, mode, saveMode } = params
  const safeGroup = clampGroup(params.groupSize)
  if (items.length === 0) return []

  const formatLabel = (item: EditableReceiptItem, suffix = '') => {
    const qtyPrefix = clampQuantity(item.quantity) > 1 ? `${clampQuantity(item.quantity)}× ` : ''
    const base =
      item.originalName && item.originalName !== item.name
        ? `${item.name} (${item.originalName})`
        : item.name
    return `${qtyPrefix}${base}${suffix}`
  }

  if (!summary.isSplitActive || saveMode === 'I_PAID_FULL_BILL') {
    return items.map((item) => ({
      name: formatLabel(item),
      amountMinor: itemLineTotalMinor(item),
    }))
  }

  if (mode === 'EVEN') {
    return items.map((item) => ({
      name: formatLabel(item, ` (÷${safeGroup})`),
      amountMinor: Math.round(itemLineTotalMinor(item) / safeGroup),
    }))
  }

  return items
    .filter((it) => it.included && itemMyShareMinor(it) > 0)
    .map((item) => ({
      name: formatLabel(item, clampGroup(item.sharedBy) > 1 ? ` (÷${clampGroup(item.sharedBy)})` : ''),
      amountMinor: itemMyShareMinor(item),
    }))
}
