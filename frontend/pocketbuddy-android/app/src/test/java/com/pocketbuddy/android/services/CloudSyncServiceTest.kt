package com.pocketbuddy.android.services

import com.google.gson.JsonParser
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
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import kotlin.concurrent.thread

class CloudSyncServiceTest {

    private class FakeLocalStore(
        private val freshEmpty: Boolean = false,
        private val snapshot: LocalSyncSnapshot = LocalSyncSnapshot(
            emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList()
        )
    ) : CloudSyncLocalStore {
        var appliedChanges: CloudSyncChanges? = null
        var replaceEmptySeededFlag: Boolean = false

        override suspend fun isFreshEmptyLocalState(): Boolean = freshEmpty
        override suspend fun readLocalSyncSnapshot(): LocalSyncSnapshot = snapshot
        override suspend fun applyCloudChanges(
            changes: CloudSyncChanges,
            replaceEmptySeededWallets: Boolean,
            cleanLocalStampMillis: Long
        ): Int {
            appliedChanges = changes
            replaceEmptySeededFlag = replaceEmptySeededWallets
            return changes.totalCount
        }
    }

    @Test
    fun isoUtcTimestampRoundTripsExactMilliseconds() {
        val millis = 1796804130123L
        val iso = CloudSyncService.formatIsoUtcMillis(millis)
        assertTrue(iso.endsWith("Z"))
        assertEquals(millis, CloudSyncService.parseIsoToMillis(iso))
        assertEquals(millis, CloudSyncService.parseIsoToMillis(iso.replace("Z", "+00:00")))
    }

    @Test
    fun buildSyncRequestJsonMapsLocalIdsToUuidsAndFiltersDeltasIncludingTombstones() {
        val service = CloudSyncService(FakeLocalStore(), baseUrlProvider = { "http://127.0.0.1" })
        val catUuid = "11111111-1111-1111-1111-111111111111"
        val cashUuid = "22222222-2222-2222-2222-222222222222"
        val bankUuid = "33333333-3333-3333-3333-333333333333"
        val txUuid = "44444444-4444-4444-4444-444444444444"
        val deletedTxUuid = "55555555-5555-5555-5555-555555555555"
        val itemUuid = "66666666-6666-6666-6666-666666666666"
        val budgetUuid = "77777777-7777-7777-7777-777777777777"
        val ruleUuid = "88888888-8888-8888-8888-888888888888"

        val snapshot = LocalSyncSnapshot(
            accounts = listOf(
                AccountEntity(id = 1L, name = "Tiền mặt", type = AccountType.CASH, initialBalance = 1_500_000L, currencyCode = "VND", syncId = cashUuid, updatedAtMillis = 1000L, isDeleted = false),
                AccountEntity(id = 2L, name = "Revolut", type = AccountType.BANK, initialBalance = 5_000L, currencyCode = "EUR", syncId = bankUuid, updatedAtMillis = 5000L, isDeleted = false)
            ),
            categories = listOf(
                CategoryEntity(id = 10L, name = "Ăn uống", type = TransactionType.EXPENSE, isDefault = true, sortOrder = 1, syncId = catUuid, updatedAtMillis = 1000L, isDeleted = false)
            ),
            transactions = listOf(
                TransactionEntity(id = 100L, type = TransactionType.EXPENSE, amount = 95_000L, currencyCode = "VND", accountId = 1L, categoryId = 10L, merchantName = "Phở Thìn", source = TransactionSource.OCR, syncId = txUuid, updatedAtMillis = 2000L, isDeleted = false),
                TransactionEntity(id = 101L, type = TransactionType.EXPENSE, amount = 40_000L, currencyCode = "VND", accountId = 1L, categoryId = 10L, syncId = deletedTxUuid, updatedAtMillis = 6000L, isDeleted = true)
            ),
            transactionItems = listOf(
                TransactionItemEntity(id = 1000L, transactionId = 100L, itemName = "Phở bò", quantity = 1.0, unitPrice = 95_000L, lineTotal = 95_000L, syncId = itemUuid, updatedAtMillis = 2000L, isDeleted = false)
            ),
            budgets = listOf(
                BudgetEntity(id = 200L, categoryId = 10L, yearMonth = "2026-12", limitAmount = 3_000_000L, updatedAt = 5500L, syncId = budgetUuid, isDeleted = false)
            ),
            keywordRules = listOf(
                KeywordRuleEntity(id = 300L, keyword = "pho thin", categoryId = 10L, type = TransactionType.EXPENSE, usageCount = 3, syncId = ruleUuid, updatedAtMillis = 5500L, isDeleted = false)
            )
        )

        val initialJson = service.buildSyncRequestJson(
            snapshot,
            lastSyncedAtIso = null,
            lastServerSyncMillis = 0L,
            lastLocalSyncMillis = 0L,
            profile = null
        )
        val initRoot = JsonParser.parseString(initialJson).asJsonObject
        assertEquals(2, initRoot.getAsJsonArray("accounts").size())
        assertEquals(1, initRoot.getAsJsonArray("transactions").size())
        val txObj = initRoot.getAsJsonArray("transactions")[0].asJsonObject
        assertEquals(cashUuid, txObj.get("accountId").asString)
        assertEquals(catUuid, txObj.get("categoryId").asString)
        assertEquals("OCR", txObj.get("source").asString)
        assertEquals(1, txObj.getAsJsonArray("items").size())
        assertEquals(itemUuid, txObj.getAsJsonArray("items")[0].asJsonObject.get("id").asString)

        val deltaJson = service.buildSyncRequestJson(
            snapshot,
            lastSyncedAtIso = CloudSyncService.formatIsoUtcMillis(3000L),
            lastServerSyncMillis = 9_999_999_000L, // Simulate server clock way ahead of local clock!
            lastLocalSyncMillis = 3000L,
            profile = CloudProfilePush("Bao", "vnd", 5)
        )
        val deltaRoot = JsonParser.parseString(deltaJson).asJsonObject
        assertEquals(1, deltaRoot.getAsJsonArray("accounts").size())
        assertEquals(bankUuid, deltaRoot.getAsJsonArray("accounts")[0].asJsonObject.get("id").asString)
        assertEquals(0, deltaRoot.getAsJsonArray("categories").size())
        assertEquals(1, deltaRoot.getAsJsonArray("transactions").size())
        val deltaTx = deltaRoot.getAsJsonArray("transactions")[0].asJsonObject
        assertEquals(deletedTxUuid, deltaTx.get("id").asString)
        assertTrue(deltaTx.get("isDeleted").asBoolean)
        assertTrue(CloudSyncService.parseIsoToMillis(deltaTx.get("updatedAt").asString) > 9_999_999_000L)
        assertEquals("VND", deltaRoot.getAsJsonObject("profile").get("baseCurrency").asString)
    }

    @Test
    fun parseSyncResponseJsonParsesFullDotNetSyncPayloadAccurately() {
        val service = CloudSyncService(FakeLocalStore(), baseUrlProvider = { "http://127.0.0.1" })
        val raw = """
            {
              "serverTimestamp": "2026-12-09T08:15:30.250Z",
              "profile": {
                "id": "user-123",
                "email": "bao@pocketbuddy.test",
                "displayName": "Pham Bao",
                "baseCurrency": "EUR",
                "cycleStartDay": 10
              },
              "changes": {
                "accounts": [
                  {
                    "id": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
                    "name": "MoMo",
                    "type": "E_WALLET",
                    "initialBalance": 500000,
                    "currencyCode": "VND",
                    "iconKey": "wallet",
                    "colorHex": 4280241725,
                    "linkedPackageName": "com.mservice.momotransfer",
                    "isArchived": false,
                    "createdAt": 1796800000000,
                    "updatedAt": "2026-12-09T08:15:30.250Z",
                    "isDeleted": false
                  }
                ],
                "categories": [
                  {
                    "id": "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb",
                    "name": "Lương",
                    "type": "INCOME",
                    "iconKey": "work",
                    "colorHex": 4280190025,
                    "isDefault": true,
                    "sortOrder": 1,
                    "updatedAt": "2026-12-09T08:15:30.250Z",
                    "isDeleted": false
                  }
                ],
                "transactions": [
                  {
                    "id": "cccccccc-cccc-cccc-cccc-cccccccccccc",
                    "type": "EXPENSE",
                    "amount": 185000,
                    "currencyCode": "VND",
                    "accountId": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
                    "toAccountId": null,
                    "toAmount": null,
                    "categoryId": "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb",
                    "merchantName": "WinMart+",
                    "note": "Siêu thị",
                    "transactionTimeMillis": 1796800100000,
                    "source": "OCR",
                    "createdAt": 1796800100000,
                    "updatedAt": "2026-12-09T08:15:30.250Z",
                    "isDeleted": false,
                    "items": [
                      {
                        "id": "dddddddd-dddd-dddd-dddd-dddddddddddd",
                        "transactionId": "cccccccc-cccc-cccc-cccc-cccccccccccc",
                        "itemName": "Sữa tươi",
                        "quantity": 2.0,
                        "unitPrice": 35000,
                        "lineTotal": 70000,
                        "updatedAt": "2026-12-09T08:15:30.250Z",
                        "isDeleted": false
                      }
                    ]
                  }
                ],
                "budgets": [
                  {
                    "id": "eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee",
                    "categoryId": "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb",
                    "yearMonth": "2026-12",
                    "limitAmount": 4000000,
                    "updatedAt": "2026-12-09T08:15:30.250Z",
                    "isDeleted": false
                  }
                ],
                "keywordRules": []
              },
              "summary": {
                "acceptedCount": 4,
                "skippedStaleCount": 1,
                "rejectedCount": 0,
                "rejections": []
              }
            }
        """.trimIndent()

        val parsed = service.parseSyncResponseJson(raw)
        assertNotNull(parsed)
        parsed!!
        assertEquals("Pham Bao", parsed.profile.displayName)
        assertEquals("EUR", parsed.profile.baseCurrency)
        assertEquals(AccountType.E_WALLET, parsed.changes.accounts.single().type)
        assertEquals(TransactionType.INCOME, parsed.changes.categories.single().type)
        val tx = parsed.changes.transactions.single()
        assertEquals(TransactionSource.OCR, tx.source)
        assertEquals(1, tx.items.size)
        assertEquals("Sữa tươi", tx.items[0].itemName)
        assertEquals(4, parsed.summary.acceptedCount)
        assertEquals(1, parsed.summary.skippedStaleCount)
    }

    @Test
    fun syncNowPullsCloudSnapshotFirstOnFreshDeviceWithoutPushingDuplicateDefaults() = runBlocking {
        val responseJson = """
            {
              "serverTimestamp": "2026-12-09T09:00:00.000Z",
              "profile": { "id": "u1", "email": "u1@test.com", "displayName": "Bao", "baseCurrency": "VND", "cycleStartDay": 1 },
              "changes": {
                "accounts": [
                  {
                    "id": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
                    "name": "Techcombank",
                    "type": "BANK",
                    "initialBalance": 5000000,
                    "currencyCode": "VND",
                    "iconKey": "bank",
                    "colorHex": 4280241725,
                    "linkedPackageName": null,
                    "isArchived": false,
                    "createdAt": 1796800000000,
                    "updatedAt": "2026-12-09T09:00:00.000Z",
                    "isDeleted": false
                  }
                ],
                "categories": [],
                "transactions": [],
                "budgets": [],
                "keywordRules": []
              },
              "summary": { "acceptedCount": 0, "skippedStaleCount": 0, "rejectedCount": 0, "rejections": [] }
            }
        """.trimIndent()

        var capturedRequestLine = ""
        var capturedAuthHeader = ""
        val serverSocket = ServerSocket(0)
        val serverThread = thread(isDaemon = true) {
            serverSocket.accept().use { client ->
                val reader = BufferedReader(InputStreamReader(client.getInputStream()))
                capturedRequestLine = reader.readLine().orEmpty()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isBlank()) break
                    if (line.startsWith("Authorization:", ignoreCase = true)) {
                        capturedAuthHeader = line.substringAfter(":").trim()
                    }
                }
                val bytes = responseJson.toByteArray(Charsets.UTF_8)
                val httpResp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
                client.getOutputStream().use { out ->
                    out.write(httpResp.toByteArray(Charsets.UTF_8))
                    out.write(bytes)
                    out.flush()
                }
            }
        }

        try {
            val fakeStore = FakeLocalStore(freshEmpty = true)
            val service = CloudSyncService(fakeStore, baseUrlProvider = { "http://127.0.0.1:${serverSocket.localPort}" })
            val outcome = service.syncNow(
                accessToken = "jwt-fresh-123",
                lastSyncedAtIso = null,
                lastServerSyncMillis = 0L,
                lastLocalSyncMillis = 0L,
                localProfile = null
            ).getOrThrow()

            serverThread.join(2000)
            assertTrue(capturedRequestLine.startsWith("GET /api/sync/pull"))
            assertEquals("Bearer jwt-fresh-123", capturedAuthHeader)
            assertEquals(0, outcome.pushedAccepted)
            assertEquals(1, outcome.pulledApplied)
            assertTrue(fakeStore.replaceEmptySeededFlag)
            assertFalse(outcome.serverTimestampIso.isBlank())

            val msgVi = CloudSyncService.formatSyncSuccessMessage(outcome, AppLanguage.VI)
            assertTrue(msgVi.contains("Tải về 1"))
        } finally {
            serverSocket.close()
        }
    }
}
