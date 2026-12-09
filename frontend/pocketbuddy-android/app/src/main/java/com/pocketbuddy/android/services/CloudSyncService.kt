package com.pocketbuddy.android.services

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.pocketbuddy.android.BuildConfig
import com.pocketbuddy.android.domain.AppLanguage
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.AccountType
import com.pocketbuddy.android.domain.model.BudgetEntity
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.KeywordRuleEntity
import com.pocketbuddy.android.domain.model.TransactionEntity
import com.pocketbuddy.android.domain.model.TransactionItemEntity
import com.pocketbuddy.android.domain.model.TransactionSource
import com.pocketbuddy.android.domain.model.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.OffsetDateTime

data class RemoteAccountDto(
    val id: String,
    val name: String,
    val type: AccountType,
    val initialBalance: Long,
    val currencyCode: String,
    val iconKey: String,
    val colorHex: Long,
    val linkedPackageName: String?,
    val isArchived: Boolean,
    val createdAt: Long,
    val updatedAtMillis: Long,
    val isDeleted: Boolean
)

data class RemoteCategoryDto(
    val id: String,
    val name: String,
    val type: TransactionType,
    val iconKey: String,
    val colorHex: Long,
    val isDefault: Boolean,
    val sortOrder: Int,
    val updatedAtMillis: Long,
    val isDeleted: Boolean
)

data class RemoteTransactionItemDto(
    val id: String,
    val transactionId: String,
    val itemName: String,
    val quantity: Double,
    val unitPrice: Long,
    val lineTotal: Long,
    val updatedAtMillis: Long,
    val isDeleted: Boolean
)

data class RemoteTransactionDto(
    val id: String,
    val type: TransactionType,
    val amount: Long,
    val currencyCode: String,
    val accountId: String,
    val toAccountId: String?,
    val toAmount: Long?,
    val categoryId: String?,
    val merchantName: String?,
    val note: String?,
    val transactionTimeMillis: Long,
    val source: TransactionSource,
    val createdAt: Long,
    val updatedAtMillis: Long,
    val isDeleted: Boolean,
    val items: List<RemoteTransactionItemDto>
)

data class RemoteBudgetDto(
    val id: String,
    val categoryId: String,
    val yearMonth: String,
    val limitAmount: Long,
    val updatedAtMillis: Long,
    val isDeleted: Boolean
)

data class RemoteKeywordRuleDto(
    val id: String,
    val keyword: String,
    val categoryId: String,
    val type: TransactionType,
    val usageCount: Int,
    val updatedAtMillis: Long,
    val isDeleted: Boolean
)

data class CloudSyncChanges(
    val accounts: List<RemoteAccountDto> = emptyList(),
    val categories: List<RemoteCategoryDto> = emptyList(),
    val transactions: List<RemoteTransactionDto> = emptyList(),
    val budgets: List<RemoteBudgetDto> = emptyList(),
    val keywordRules: List<RemoteKeywordRuleDto> = emptyList()
) {
    val totalCount: Int
        get() = accounts.size + categories.size + transactions.size + budgets.size + keywordRules.size
}

data class CloudSyncSummary(
    val acceptedCount: Int,
    val skippedStaleCount: Int,
    val rejectedCount: Int
)

data class CloudSyncPayloadResponse(
    val serverTimestampIso: String,
    val serverTimestampMillis: Long,
    val profile: AuthUserProfile,
    val changes: CloudSyncChanges,
    val summary: CloudSyncSummary
)

data class CloudSyncOutcome(
    val serverTimestampIso: String,
    val serverTimestampMillis: Long,
    val localSyncTimestampMillis: Long,
    val profile: AuthUserProfile,
    val pushedAccepted: Int,
    val pulledApplied: Int,
    val skippedStale: Int,
    val rejectedCount: Int
)

data class LocalSyncSnapshot(
    val accounts: List<AccountEntity>,
    val categories: List<CategoryEntity>,
    val transactions: List<TransactionEntity>,
    val transactionItems: List<TransactionItemEntity>,
    val budgets: List<BudgetEntity>,
    val keywordRules: List<KeywordRuleEntity>
)

data class CloudProfilePush(
    val displayName: String,
    val baseCurrency: String,
    val cycleStartDay: Int
)

interface CloudSyncLocalStore {
    suspend fun isFreshEmptyLocalState(): Boolean
    suspend fun readLocalSyncSnapshot(): LocalSyncSnapshot
    suspend fun applyCloudChanges(
        changes: CloudSyncChanges,
        replaceEmptySeededWallets: Boolean,
        cleanLocalStampMillis: Long
    ): Int
}

/**
 * Zero-bloat two-way offline-first cloud sync client for PocketBuddy.Api (/api/sync).
 * Uses dual cursors (server ISO cursor for pull, local monotonic clock for push) so device/server
 * clock skew never skips local edits or causes ping-pong re-pushes.
 */
class CloudSyncService(
    private val localStore: CloudSyncLocalStore,
    private val baseUrlProvider: () -> String = { BuildConfig.API_BASE_URL.trimEnd('/') }
) {
    private val gson = Gson()

    suspend fun syncNow(
        accessToken: String,
        lastSyncedAtIso: String?,
        lastServerSyncMillis: Long,
        lastLocalSyncMillis: Long,
        localProfile: CloudProfilePush?
    ): Result<CloudSyncOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val localSyncStartedAt = System.currentTimeMillis()
            val cleanLocalStamp = (localSyncStartedAt - 2_000L).coerceAtLeast(1L)
            val isInitialSync = lastSyncedAtIso.isNullOrBlank()
            val freshLocal = isInitialSync && localStore.isFreshEmptyLocalState()

            // Fresh device / fresh reinstall check: pull cloud snapshot first so we do not push
            // a duplicate empty default "Tiền mặt · 0đ" wallet or duplicate 15 default categories.
            if (freshLocal) {
                val pullResp = executePull(accessToken, sinceIso = null)
                if (pullResp.changes.totalCount > 0) {
                    val applied = localStore.applyCloudChanges(
                        changes = pullResp.changes,
                        replaceEmptySeededWallets = true,
                        cleanLocalStampMillis = cleanLocalStamp
                    )
                    return@runCatching CloudSyncOutcome(
                        serverTimestampIso = pullResp.serverTimestampIso,
                        serverTimestampMillis = pullResp.serverTimestampMillis,
                        localSyncTimestampMillis = localSyncStartedAt,
                        profile = pullResp.profile,
                        pushedAccepted = 0,
                        pulledApplied = applied,
                        skippedStale = 0,
                        rejectedCount = 0
                    )
                }
            }

            val snapshot = localStore.readLocalSyncSnapshot()
            val requestBody = buildSyncRequestJson(
                snapshot = snapshot,
                lastSyncedAtIso = lastSyncedAtIso,
                lastServerSyncMillis = lastServerSyncMillis,
                lastLocalSyncMillis = lastLocalSyncMillis,
                profile = localProfile
            )

            val response = executePostSync(accessToken, requestBody)
            val applied = localStore.applyCloudChanges(
                changes = response.changes,
                replaceEmptySeededWallets = false,
                cleanLocalStampMillis = cleanLocalStamp
            )

            CloudSyncOutcome(
                serverTimestampIso = response.serverTimestampIso,
                serverTimestampMillis = response.serverTimestampMillis,
                localSyncTimestampMillis = localSyncStartedAt,
                profile = response.profile,
                pushedAccepted = response.summary.acceptedCount,
                pulledApplied = applied,
                skippedStale = response.summary.skippedStaleCount,
                rejectedCount = response.summary.rejectedCount
            )
        }
    }

    internal suspend fun executePull(accessToken: String, sinceIso: String?): CloudSyncPayloadResponse {
        val base = baseUrlProvider().trimEnd('/')
        val url = if (sinceIso.isNullOrBlank()) {
            "$base/api/sync/pull"
        } else {
            "$base/api/sync/pull?since=${URLEncoder.encode(sinceIso, "UTF-8")}"
        }
        val (code, body) = sendJsonRequest("GET", url, bodyJson = null, bearerToken = accessToken)
        if (code !in 200..299) {
            throw AuthApiException(code, AuthApiService.extractProblemErrorMessage(code, body))
        }
        return parseSyncResponseJson(body)
            ?: throw AuthApiException(code, "Unexpected empty sync pull response")
    }

    internal suspend fun executePostSync(accessToken: String, requestJson: String): CloudSyncPayloadResponse {
        val base = baseUrlProvider().trimEnd('/')
        val (code, body) = sendJsonRequest("POST", "$base/api/sync", bodyJson = requestJson, bearerToken = accessToken)
        if (code !in 200..299) {
            throw AuthApiException(code, AuthApiService.extractProblemErrorMessage(code, body))
        }
        return parseSyncResponseJson(body)
            ?: throw AuthApiException(code, "Unexpected empty sync response")
    }

    internal fun buildSyncRequestJson(
        snapshot: LocalSyncSnapshot,
        lastSyncedAtIso: String?,
        lastServerSyncMillis: Long,
        lastLocalSyncMillis: Long,
        profile: CloudProfilePush?
    ): String {
        val isInitial = lastSyncedAtIso.isNullOrBlank() || lastLocalSyncMillis <= 0L
        val accountSyncIdById = snapshot.accounts.associate { it.id to it.syncId }
        val categorySyncIdById = snapshot.categories.associate { it.id to it.syncId }
        val itemsByTxId = snapshot.transactionItems.groupBy { it.transactionId }

        fun shouldPush(localUpdatedAtMillis: Long, isDeleted: Boolean): Boolean {
            if (isInitial) return !isDeleted
            return localUpdatedAtMillis >= lastLocalSyncMillis
        }

        // Skew-safe wire timestamp: if this phone's clock is behind server UTC, ensure genuinely-edited
        // local records carry a timestamp strictly newer than our prior server sync cursor for LWW.
        fun wireUpdatedAtIso(localUpdatedAtMillis: Long): String {
            val adjusted = if (!isInitial && lastServerSyncMillis > 0L) {
                maxOf(localUpdatedAtMillis, lastServerSyncMillis + 1L)
            } else {
                localUpdatedAtMillis
            }
            return formatIsoUtcMillis(adjusted)
        }

        val categoriesPayload = snapshot.categories
            .filter { shouldPush(it.updatedAtMillis, it.isDeleted) }
            .map { cat ->
                mapOf(
                    "id" to cat.syncId,
                    "name" to cat.name,
                    "type" to if (cat.type == TransactionType.INCOME) "INCOME" else "EXPENSE",
                    "iconKey" to cat.iconKey,
                    "colorHex" to cat.colorHex,
                    "isDefault" to cat.isDefault,
                    "sortOrder" to cat.sortOrder,
                    "updatedAt" to wireUpdatedAtIso(cat.updatedAtMillis),
                    "isDeleted" to cat.isDeleted
                )
            }

        val accountsPayload = snapshot.accounts
            .filter { shouldPush(it.updatedAtMillis, it.isDeleted) }
            .map { acc ->
                mapOf(
                    "id" to acc.syncId,
                    "name" to acc.name,
                    "type" to acc.type.name,
                    "initialBalance" to acc.initialBalance,
                    "currencyCode" to acc.currencyCode.uppercase(),
                    "iconKey" to acc.iconKey,
                    "colorHex" to acc.colorHex,
                    "linkedPackageName" to acc.linkedPackageName,
                    "isArchived" to acc.isArchived,
                    "createdAt" to acc.createdAt,
                    "updatedAt" to wireUpdatedAtIso(acc.updatedAtMillis),
                    "isDeleted" to acc.isDeleted
                )
            }

        val transactionsPayload = snapshot.transactions
            .filter { shouldPush(it.updatedAtMillis, it.isDeleted) }
            .mapNotNull { tx ->
                val accountGuid = accountSyncIdById[tx.accountId] ?: return@mapNotNull null
                val toAccountGuid = tx.toAccountId?.let { accountSyncIdById[it] }
                if (tx.type == TransactionType.TRANSFER && (toAccountGuid == null || toAccountGuid == accountGuid)) {
                    return@mapNotNull null
                }
                val categoryGuid = if (tx.type == TransactionType.TRANSFER) null else tx.categoryId?.let { categorySyncIdById[it] }
                val activeItems = itemsByTxId[tx.id].orEmpty().filter { !it.isDeleted }.map { li ->
                    mapOf(
                        "id" to li.syncId,
                        "itemName" to li.itemName,
                        "quantity" to li.quantity.coerceAtLeast(0.001),
                        "unitPrice" to li.unitPrice.coerceAtLeast(0L),
                        "lineTotal" to li.lineTotal.coerceAtLeast(0L),
                        "updatedAt" to wireUpdatedAtIso(li.updatedAtMillis),
                        "isDeleted" to false
                    )
                }
                mapOf(
                    "id" to tx.syncId,
                    "type" to tx.type.name,
                    "amount" to tx.amount.coerceAtLeast(1L),
                    "currencyCode" to tx.currencyCode.uppercase(),
                    "accountId" to accountGuid,
                    "toAccountId" to toAccountGuid,
                    "toAmount" to tx.toAmount?.takeIf { it > 0L },
                    "categoryId" to categoryGuid,
                    "merchantName" to tx.merchantName,
                    "note" to tx.note,
                    "transactionTimeMillis" to tx.transactionTimeMillis,
                    "source" to tx.source.name,
                    "createdAt" to tx.createdAt,
                    "updatedAt" to wireUpdatedAtIso(tx.updatedAtMillis),
                    "isDeleted" to tx.isDeleted,
                    "items" to activeItems
                )
            }

        val budgetsPayload = snapshot.budgets
            .filter { shouldPush(it.updatedAt, it.isDeleted) }
            .mapNotNull { budget ->
                val categoryGuid = categorySyncIdById[budget.categoryId] ?: return@mapNotNull null
                mapOf(
                    "id" to budget.syncId,
                    "categoryId" to categoryGuid,
                    "yearMonth" to budget.yearMonth,
                    "limitAmount" to budget.limitAmount.coerceAtLeast(1L),
                    "updatedAt" to wireUpdatedAtIso(budget.updatedAt),
                    "isDeleted" to budget.isDeleted
                )
            }

        val rulesPayload = snapshot.keywordRules
            .filter { shouldPush(it.updatedAtMillis, it.isDeleted) }
            .mapNotNull { rule ->
                val categoryGuid = categorySyncIdById[rule.categoryId] ?: return@mapNotNull null
                mapOf(
                    "id" to rule.syncId,
                    "keyword" to rule.keyword.trim().lowercase(),
                    "categoryId" to categoryGuid,
                    "type" to rule.type.name,
                    "usageCount" to rule.usageCount.coerceAtLeast(1),
                    "updatedAt" to wireUpdatedAtIso(rule.updatedAtMillis),
                    "isDeleted" to rule.isDeleted
                )
            }

        val root = linkedMapOf<String, Any?>(
            "lastSyncedAt" to lastSyncedAtIso?.takeIf { it.isNotBlank() },
            "accounts" to accountsPayload,
            "categories" to categoriesPayload,
            "transactions" to transactionsPayload,
            "budgets" to budgetsPayload,
            "keywordRules" to rulesPayload
        )
        if (profile != null) {
            root["profile"] = mapOf(
                "displayName" to profile.displayName.trim(),
                "baseCurrency" to profile.baseCurrency.trim().uppercase(),
                "cycleStartDay" to profile.cycleStartDay.coerceIn(1, 28)
            )
        }
        return gson.toJson(root)
    }

    internal fun parseSyncResponseJson(json: String): CloudSyncPayloadResponse? {
        return runCatching {
            val root = JsonParser.parseString(json).asJsonObject
            val serverIso = root.getStringOrNull("serverTimestamp") ?: return null
            val serverMillis = parseIsoToMillis(serverIso)
            val profileObj = root.getAsJsonObject("profile") ?: return null
            val profile = AuthUserProfile(
                id = profileObj.getStringOrNull("id") ?: return null,
                email = profileObj.getStringOrNull("email").orEmpty(),
                displayName = profileObj.getStringOrNull("displayName").orEmpty(),
                baseCurrency = profileObj.getStringOrNull("baseCurrency") ?: "VND",
                cycleStartDay = (profileObj.getIntOrDefault("cycleStartDay", 1)).coerceIn(1, 28)
            )

            val changesObj = root.getAsJsonObject("changes") ?: JsonObject()
            val accounts = changesObj.getArrayOrEmpty("accounts").mapNotNull { el ->
                val o = el.asJsonObject
                RemoteAccountDto(
                    id = o.getStringOrNull("id") ?: return@mapNotNull null,
                    name = o.getStringOrNull("name").orEmpty(),
                    type = parseEnum(o.getStringOrNull("type"), AccountType.CASH),
                    initialBalance = o.getLongOrDefault("initialBalance", 0L),
                    currencyCode = o.getStringOrNull("currencyCode") ?: "VND",
                    iconKey = o.getStringOrNull("iconKey") ?: "wallet",
                    colorHex = o.getLongOrDefault("colorHex", 0xFF263D35L),
                    linkedPackageName = o.getStringOrNull("linkedPackageName"),
                    isArchived = o.getBoolOrDefault("isArchived", false),
                    createdAt = o.getLongOrDefault("createdAt", serverMillis),
                    updatedAtMillis = parseIsoToMillis(o.getStringOrNull("updatedAt"), serverMillis),
                    isDeleted = o.getBoolOrDefault("isDeleted", false)
                )
            }

            val categories = changesObj.getArrayOrEmpty("categories").mapNotNull { el ->
                val o = el.asJsonObject
                val rawType = o.getStringOrNull("type")
                val txType = if (rawType.equals("INCOME", ignoreCase = true)) {
                    TransactionType.INCOME
                } else {
                    TransactionType.EXPENSE
                }
                RemoteCategoryDto(
                    id = o.getStringOrNull("id") ?: return@mapNotNull null,
                    name = o.getStringOrNull("name").orEmpty(),
                    type = txType,
                    iconKey = o.getStringOrNull("iconKey") ?: "category",
                    colorHex = o.getLongOrDefault("colorHex", 0xFF263D35L),
                    isDefault = o.getBoolOrDefault("isDefault", false),
                    sortOrder = o.getIntOrDefault("sortOrder", 0),
                    updatedAtMillis = parseIsoToMillis(o.getStringOrNull("updatedAt"), serverMillis),
                    isDeleted = o.getBoolOrDefault("isDeleted", false)
                )
            }

            val transactions = changesObj.getArrayOrEmpty("transactions").mapNotNull { el ->
                val o = el.asJsonObject
                val txId = o.getStringOrNull("id") ?: return@mapNotNull null
                val txAccountId = o.getStringOrNull("accountId") ?: return@mapNotNull null
                val items = o.getArrayOrEmpty("items").mapNotNull { itemEl ->
                    val io = itemEl.asJsonObject
                    RemoteTransactionItemDto(
                        id = io.getStringOrNull("id") ?: return@mapNotNull null,
                        transactionId = io.getStringOrNull("transactionId") ?: txId,
                        itemName = io.getStringOrNull("itemName").orEmpty(),
                        quantity = io.getDoubleOrDefault("quantity", 1.0),
                        unitPrice = io.getLongOrDefault("unitPrice", 0L),
                        lineTotal = io.getLongOrDefault("lineTotal", 0L),
                        updatedAtMillis = parseIsoToMillis(io.getStringOrNull("updatedAt"), serverMillis),
                        isDeleted = io.getBoolOrDefault("isDeleted", false)
                    )
                }
                RemoteTransactionDto(
                    id = txId,
                    type = parseEnum(o.getStringOrNull("type"), TransactionType.EXPENSE),
                    amount = o.getLongOrDefault("amount", 0L),
                    currencyCode = o.getStringOrNull("currencyCode") ?: "VND",
                    accountId = txAccountId,
                    toAccountId = o.getStringOrNull("toAccountId"),
                    toAmount = o.getLongOrNull("toAmount"),
                    categoryId = o.getStringOrNull("categoryId"),
                    merchantName = o.getStringOrNull("merchantName"),
                    note = o.getStringOrNull("note"),
                    transactionTimeMillis = o.getLongOrDefault("transactionTimeMillis", serverMillis),
                    source = parseEnum(o.getStringOrNull("source"), TransactionSource.MANUAL),
                    createdAt = o.getLongOrDefault("createdAt", serverMillis),
                    updatedAtMillis = parseIsoToMillis(o.getStringOrNull("updatedAt"), serverMillis),
                    isDeleted = o.getBoolOrDefault("isDeleted", false),
                    items = items
                )
            }

            val budgets = changesObj.getArrayOrEmpty("budgets").mapNotNull { el ->
                val o = el.asJsonObject
                RemoteBudgetDto(
                    id = o.getStringOrNull("id") ?: return@mapNotNull null,
                    categoryId = o.getStringOrNull("categoryId") ?: return@mapNotNull null,
                    yearMonth = o.getStringOrNull("yearMonth") ?: return@mapNotNull null,
                    limitAmount = o.getLongOrDefault("limitAmount", 0L),
                    updatedAtMillis = parseIsoToMillis(o.getStringOrNull("updatedAt"), serverMillis),
                    isDeleted = o.getBoolOrDefault("isDeleted", false)
                )
            }

            val keywordRules = changesObj.getArrayOrEmpty("keywordRules").mapNotNull { el ->
                val o = el.asJsonObject
                RemoteKeywordRuleDto(
                    id = o.getStringOrNull("id") ?: return@mapNotNull null,
                    keyword = o.getStringOrNull("keyword") ?: return@mapNotNull null,
                    categoryId = o.getStringOrNull("categoryId") ?: return@mapNotNull null,
                    type = parseEnum(o.getStringOrNull("type"), TransactionType.EXPENSE),
                    usageCount = o.getIntOrDefault("usageCount", 1),
                    updatedAtMillis = parseIsoToMillis(o.getStringOrNull("updatedAt"), serverMillis),
                    isDeleted = o.getBoolOrDefault("isDeleted", false)
                )
            }

            val summaryObj = root.getAsJsonObject("summary") ?: JsonObject()
            val summary = CloudSyncSummary(
                acceptedCount = summaryObj.getIntOrDefault("acceptedCount", 0),
                skippedStaleCount = summaryObj.getIntOrDefault("skippedStaleCount", 0),
                rejectedCount = summaryObj.getIntOrDefault("rejectedCount", 0)
            )

            CloudSyncPayloadResponse(
                serverTimestampIso = serverIso,
                serverTimestampMillis = serverMillis,
                profile = profile,
                changes = CloudSyncChanges(
                    accounts = accounts,
                    categories = categories,
                    transactions = transactions,
                    budgets = budgets,
                    keywordRules = keywordRules
                ),
                summary = summary
            )
        }.getOrNull()
    }

    private fun sendJsonRequest(
        method: String,
        urlString: String,
        bodyJson: String?,
        bearerToken: String
    ): Pair<Int, String> {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "PocketBuddy-Android/1.0")
            setRequestProperty("Authorization", "Bearer $bearerToken")
            if (bodyJson != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        return try {
            if (bodyJson != null) {
                conn.outputStream.use { it.write(bodyJson.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val responseBody = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            code to responseBody
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 25_000
        private const val READ_TIMEOUT_MS = 30_000

        fun formatIsoUtcMillis(epochMillis: Long): String {
            val safe = epochMillis.coerceAtLeast(1L)
            return Instant.ofEpochMilli(safe).toString()
        }

        fun parseIsoToMillis(iso: String?, fallbackMillis: Long = System.currentTimeMillis()): Long {
            if (iso.isNullOrBlank()) return fallbackMillis
            return runCatching { Instant.parse(iso).toEpochMilli() }
                .recoverCatching { OffsetDateTime.parse(iso).toInstant().toEpochMilli() }
                .getOrDefault(fallbackMillis)
        }

        fun formatSyncSuccessMessage(outcome: CloudSyncOutcome, lang: AppLanguage): String {
            return when {
                outcome.pushedAccepted == 0 && outcome.pulledApplied == 0 -> lang.tr(
                    "Dữ liệu đã đồng bộ mới nhất",
                    "Everything is up to date"
                )
                else -> lang.tr(
                    "Đã đồng bộ xong · Đẩy ${outcome.pushedAccepted} · Tải về ${outcome.pulledApplied}",
                    "Synced · Pushed ${outcome.pushedAccepted} · Pulled ${outcome.pulledApplied}"
                )
            }
        }

        private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T {
            if (raw.isNullOrBlank()) return fallback
            return runCatching { enumValueOf<T>(raw.trim().uppercase()) }.getOrDefault(fallback)
        }

        private fun JsonObject.getStringOrNull(key: String): String? {
            val el = get(key) ?: return null
            if (el.isJsonNull) return null
            return runCatching { el.asString }.getOrNull()
        }

        private fun JsonObject.getLongOrDefault(key: String, defaultValue: Long): Long {
            val el = get(key) ?: return defaultValue
            if (el.isJsonNull) return defaultValue
            return runCatching { el.asLong }.getOrDefault(defaultValue)
        }

        private fun JsonObject.getLongOrNull(key: String): Long? {
            val el = get(key) ?: return null
            if (el.isJsonNull) return null
            return runCatching { el.asLong }.getOrNull()
        }

        private fun JsonObject.getIntOrDefault(key: String, defaultValue: Int): Int {
            val el = get(key) ?: return defaultValue
            if (el.isJsonNull) return defaultValue
            return runCatching { el.asInt }.getOrDefault(defaultValue)
        }

        private fun JsonObject.getDoubleOrDefault(key: String, defaultValue: Double): Double {
            val el = get(key) ?: return defaultValue
            if (el.isJsonNull) return defaultValue
            return runCatching { el.asDouble }.getOrDefault(defaultValue)
        }

        private fun JsonObject.getBoolOrDefault(key: String, defaultValue: Boolean): Boolean {
            val el = get(key) ?: return defaultValue
            if (el.isJsonNull) return defaultValue
            return runCatching { el.asBoolean }.getOrDefault(defaultValue)
        }

        private fun JsonObject.getArrayOrEmpty(key: String): JsonArray {
            val el = get(key) ?: return JsonArray()
            return if (el.isJsonArray) el.asJsonArray else JsonArray()
        }
    }
}
