package com.pocketbuddy.android.services

import com.pocketbuddy.android.domain.AppLanguage
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.model.PendingNotificationEntity
import com.pocketbuddy.android.domain.parser.BankParseResult
import com.pocketbuddy.android.domain.parser.VietnameseBankNotificationParser
import com.pocketbuddy.android.domain.parser.VietnameseQuickAddParser
import com.pocketbuddy.android.repository.PocketBuddyRepository

data class NotificationIngestionReport(
    val outcomeMessage: String,
    val enqueued: Boolean,
    val parsedAmount: Long? = null
)

/**
 * Shared ingestion pipeline used by both the live BankNotificationListenerService
 * and the in-app Bank Notification Simulator.
 */
class BankNotificationProcessor(
    private val repository: PocketBuddyRepository
) {
    suspend fun process(
        packageName: String,
        title: String,
        body: String,
        receivedAtMillis: Long = System.currentTimeMillis(),
        recordDebugLog: Boolean = true,
        allowUnknownPackage: Boolean = false,
        lang: AppLanguage = AppLanguage.VI
    ): NotificationIngestionReport {
        repository.ensureSeeded()

        val parseResult = VietnameseBankNotificationParser.parse(
            packageName = packageName,
            title = title,
            body = body,
            allowUnknownPackage = allowUnknownPackage
        )

        return when (parseResult) {
            is BankParseResult.Ignored -> {
                val ignoredMsg = lang.tr("Bỏ qua: ${parseResult.reason}", "Ignored: ${parseResult.reason}")
                if (recordDebugLog) {
                    repository.recordDebugLog(
                        packageName = packageName,
                        title = title,
                        rawText = body,
                        outcome = ignoredMsg
                    )
                }
                NotificationIngestionReport(
                    outcomeMessage = ignoredMsg,
                    enqueued = false
                )
            }
            is BankParseResult.Parsed -> {
                val categories = repository.getAllCategoriesOnce()
                val accounts = repository.getAllAccountsOnce()
                val rules = repository.getKeywordRulesOnce()

                val matchedAccount = repository.findAccountByLinkedPackage(packageName)
                    ?: accounts.firstOrNull {
                        FormatUtils.normalizeVietnamese(it.name).contains(
                            FormatUtils.normalizeVietnamese(parseResult.bankName.substringBefore(" ("))
                        )
                    }
                    ?: accounts.firstOrNull { it.currencyCode == parseResult.currencyCode }
                    ?: accounts.firstOrNull()

                val suggestedCategory = VietnameseQuickAddParser.predictCategory(
                    normalizedText = FormatUtils.normalizeVietnamese(parseResult.merchantOrNote),
                    type = parseResult.type,
                    categories = categories,
                    learnedRules = rules
                )

                val entity = PendingNotificationEntity(
                    packageName = packageName,
                    bankName = parseResult.bankName,
                    title = title,
                    rawText = body,
                    dedupHash = parseResult.dedupHash,
                    parsedType = parseResult.type,
                    parsedAmount = parseResult.amount,
                    currencyCode = parseResult.currencyCode,
                    parsedMerchant = parseResult.merchantOrNote,
                    suggestedCategoryId = suggestedCategory?.id,
                    suggestedAccountId = matchedAccount?.id,
                    receivedAtMillis = receivedAtMillis
                )

                val inserted = repository.enqueuePendingNotificationIfUnique(entity)
                val sign = if (parseResult.type.name == "INCOME") "+" else "-"
                val formattedAmt = CurrencyConverter.formatMoney(parseResult.amount, parseResult.currencyCode)
                val summary = if (inserted) {
                    lang.tr(
                        "Đã đưa vào Hộp thư: $sign$formattedAmt (${parseResult.bankName})",
                        "Added to Inbox: $sign$formattedAmt (${parseResult.bankName})"
                    )
                } else {
                    lang.tr(
                        "Trùng lặp (đã bỏ qua): $sign$formattedAmt (${parseResult.bankName})",
                        "Duplicate (skipped): $sign$formattedAmt (${parseResult.bankName})"
                    )
                }

                if (recordDebugLog) {
                    repository.recordDebugLog(
                        packageName = packageName,
                        title = title,
                        rawText = body,
                        outcome = summary
                    )
                }

                NotificationIngestionReport(
                    outcomeMessage = summary,
                    enqueued = inserted,
                    parsedAmount = parseResult.amount
                )
            }
        }
    }
}
