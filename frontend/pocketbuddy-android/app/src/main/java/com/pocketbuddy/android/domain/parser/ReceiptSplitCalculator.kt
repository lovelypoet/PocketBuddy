package com.pocketbuddy.android.domain.parser

import com.pocketbuddy.android.domain.AppLanguage
import com.pocketbuddy.android.domain.CurrencyConverter
import kotlin.math.roundToLong

enum class ReceiptSplitMode {
    EVEN,
    ITEMIZED
}

enum class ReceiptSplitSaveMode {
    MY_SHARE_ONLY,
    I_PAID_FULL_BILL
}

data class EditableReceiptItem(
    val id: String,
    val name: String,
    val originalName: String? = null,
    val unitPriceMinor: Long,
    val quantity: Int = 1,
    val included: Boolean = true,
    val sharedBy: Int = 1
) {
    val safeQuantity: Int get() = quantity.coerceIn(1, 99)
    val safeSharedBy: Int get() = sharedBy.coerceIn(1, 20)
    val lineTotalMinor: Long get() = unitPriceMinor.coerceAtLeast(0L) * safeQuantity

    fun myShareMinor(): Long {
        if (!included) return 0L
        return (lineTotalMinor.toDouble() / safeSharedBy.toDouble()).roundToLong()
    }
}

data class ReceiptSplitSummary(
    val billTotalMinor: Long,
    val myShareMinor: Long,
    val othersOweMinor: Long,
    val finalSaveAmountMinor: Long,
    val isSplitActive: Boolean,
    val generatedNote: String?
)

/**
 * Pure-Kotlin Receipt Editing & Group Bill Splitting Engine.
 * Supports:
 * 1) Editing scanned item quantities (-/+), prices, removing misread lines, adding missing items.
 * 2) EVEN split across N people (works both with itemized receipts and total-only receipts).
 * 3) ITEMIZED split (tick/untick items belonging to others + per-item ÷k split + proportional tax/fee).
 * 4) Recording either "My share only" (default) or "I paid full bill" with automatic group debt note.
 */
object ReceiptSplitCalculator {

    private val leadingQtyRegex = Regex("""^(\d{1,2})\s*[×xX]\s+(.+)$""")

    fun fromParsedItems(items: List<ParsedReceiptItem>): List<EditableReceiptItem> {
        return items.mapIndexed { idx, item ->
            val match = if (item.quantity == 1.0) leadingQtyRegex.find(item.name.trim()) else null
            val unpackedQty = match?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 2..99 }
            if (unpackedQty != null) {
                val cleanName = match.groupValues[2].trim()
                val unitMinor = (item.unitPriceMinor.toDouble() / unpackedQty.toDouble()).roundToLong()
                EditableReceiptItem(
                    id = "item_${idx + 1}",
                    name = cleanName,
                    originalName = item.originalName,
                    unitPriceMinor = unitMinor,
                    quantity = unpackedQty,
                    included = true,
                    sharedBy = 1
                )
            } else {
                val qtyInt = item.quantity.roundToLong().toInt().coerceIn(1, 99)
                EditableReceiptItem(
                    id = "item_${idx + 1}",
                    name = item.name,
                    originalName = item.originalName,
                    unitPriceMinor = item.unitPriceMinor,
                    quantity = qtyInt,
                    included = true,
                    sharedBy = 1
                )
            }
        }
    }

    fun calculate(
        items: List<EditableReceiptItem>,
        baseBillTotalMinor: Long?,
        initialItemsSumMinor: Long,
        mode: ReceiptSplitMode,
        groupSize: Int,
        saveMode: ReceiptSplitSaveMode,
        currencyCode: String,
        lang: AppLanguage
    ): ReceiptSplitSummary {
        val safeGroup = groupSize.coerceIn(1, 20)
        val currentItemsSum = items.sumOf { it.lineTotalMinor }

        // Preserve non-item tax/service fee when OCR read both items and a higher grand total
        val extraFeeMinor = if (
            items.isNotEmpty() &&
            baseBillTotalMinor != null &&
            initialItemsSumMinor > 0L &&
            baseBillTotalMinor > initialItemsSumMinor
        ) {
            baseBillTotalMinor - initialItemsSumMinor
        } else {
            0L
        }

        val billTotalMinor = when {
            items.isNotEmpty() -> currentItemsSum + extraFeeMinor
            baseBillTotalMinor != null && baseBillTotalMinor > 0L -> baseBillTotalMinor
            else -> 0L
        }

        val myShareMinor = when {
            billTotalMinor <= 0L -> 0L
            mode == ReceiptSplitMode.EVEN -> {
                if (safeGroup <= 1) billTotalMinor
                else (billTotalMinor.toDouble() / safeGroup.toDouble()).roundToLong()
            }
            items.isEmpty() -> {
                if (safeGroup <= 1) billTotalMinor
                else (billTotalMinor.toDouble() / safeGroup.toDouble()).roundToLong()
            }
            else -> {
                val myItemsMinor = items.sumOf { it.myShareMinor() }
                val proportionalExtra = if (extraFeeMinor > 0L && currentItemsSum > 0L) {
                    (extraFeeMinor.toDouble() * (myItemsMinor.toDouble() / currentItemsSum.toDouble())).roundToLong()
                } else {
                    0L
                }
                (myItemsMinor + proportionalExtra).coerceIn(0L, billTotalMinor)
            }
        }

        val othersOweMinor = (billTotalMinor - myShareMinor).coerceAtLeast(0L)
        val isSplitActive = when (mode) {
            ReceiptSplitMode.EVEN -> safeGroup > 1 && billTotalMinor > 0L
            ReceiptSplitMode.ITEMIZED -> billTotalMinor > 0L && (
                othersOweMinor > 0L || items.any { !it.included || it.safeSharedBy > 1 }
                )
        }

        val finalSaveAmountMinor = when {
            !isSplitActive -> billTotalMinor
            saveMode == ReceiptSplitSaveMode.I_PAID_FULL_BILL -> billTotalMinor
            else -> myShareMinor
        }

        val generatedNote = if (!isSplitActive) {
            null
        } else {
            val billFmt = CurrencyConverter.formatMoney(billTotalMinor, currencyCode)
            val mineFmt = CurrencyConverter.formatMoney(myShareMinor, currencyCode)
            val oweFmt = CurrencyConverter.formatMoney(othersOweMinor, currencyCode)
            when (saveMode) {
                ReceiptSplitSaveMode.MY_SHARE_ONLY -> when (mode) {
                    ReceiptSplitMode.EVEN -> lang.tr(
                        "Phần tôi (chia $safeGroup người · tổng bill $billFmt)",
                        "My share (split $safeGroup ways · bill $billFmt)"
                    )
                    ReceiptSplitMode.ITEMIZED -> lang.tr(
                        "Phần tôi $mineFmt / tổng bill $billFmt",
                        "My share $mineFmt / bill $billFmt"
                    )
                }
                ReceiptSplitSaveMode.I_PAID_FULL_BILL -> when (mode) {
                    ReceiptSplitMode.EVEN -> lang.tr(
                        "Trả hộ cả bill (chia $safeGroup · Phần tôi $mineFmt · Nhóm nợ $oweFmt)",
                        "Paid full bill (split $safeGroup · My share $mineFmt · Group owes $oweFmt)"
                    )
                    ReceiptSplitMode.ITEMIZED -> lang.tr(
                        "Trả hộ cả bill (Phần tôi $mineFmt · Nhóm nợ $oweFmt)",
                        "Paid full bill (My share $mineFmt · Group owes $oweFmt)"
                    )
                }
            }
        }

        return ReceiptSplitSummary(
            billTotalMinor = billTotalMinor,
            myShareMinor = myShareMinor,
            othersOweMinor = othersOweMinor,
            finalSaveAmountMinor = finalSaveAmountMinor,
            isSplitActive = isSplitActive,
            generatedNote = generatedNote
        )
    }

    fun buildAppliedResult(
        baseResult: ReceiptParseResult,
        items: List<EditableReceiptItem>,
        summary: ReceiptSplitSummary,
        mode: ReceiptSplitMode,
        saveMode: ReceiptSplitSaveMode,
        groupSize: Int
    ): ReceiptParseResult {
        val safeGroup = groupSize.coerceIn(1, 20)
        val mappedItems = when {
            items.isEmpty() -> emptyList()
            !summary.isSplitActive || saveMode == ReceiptSplitSaveMode.I_PAID_FULL_BILL -> {
                items.map { item ->
                    val label = if (item.safeQuantity > 1) "${item.safeQuantity}× ${item.name}" else item.name
                    ParsedReceiptItem(
                        name = label,
                        unitPriceMinor = item.lineTotalMinor,
                        quantity = 1.0,
                        originalName = item.originalName
                    )
                }
            }
            mode == ReceiptSplitMode.EVEN -> {
                items.map { item ->
                    val shareMinor = (item.lineTotalMinor.toDouble() / safeGroup.toDouble()).roundToLong()
                    val qtyPrefix = if (item.safeQuantity > 1) "${item.safeQuantity}× " else ""
                    ParsedReceiptItem(
                        name = "$qtyPrefix${item.name} (÷$safeGroup)",
                        unitPriceMinor = shareMinor,
                        quantity = 1.0,
                        originalName = item.originalName
                    )
                }
            }
            else -> {
                items.filter { it.included && it.myShareMinor() > 0L }.map { item ->
                    val qtyPrefix = if (item.safeQuantity > 1) "${item.safeQuantity}× " else ""
                    val splitSuffix = if (item.safeSharedBy > 1) " (÷${item.safeSharedBy})" else ""
                    ParsedReceiptItem(
                        name = "$qtyPrefix${item.name}$splitSuffix",
                        unitPriceMinor = item.myShareMinor(),
                        quantity = 1.0,
                        originalName = item.originalName
                    )
                }
            }
        }

        return baseResult.copy(
            totalAmountMinor = summary.finalSaveAmountMinor.takeIf { it > 0L },
            items = mappedItems,
            suggestedNote = summary.generatedNote
        )
    }
}
