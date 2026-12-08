using System.Net;
using System.Net.Http.Headers;
using System.Net.Http.Json;
using System.Text.Json;
using System.Text.Json.Serialization;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using PocketBuddy.Domain.Entities;
using PocketBuddy.Domain.Enums;
using PocketBuddy.Repository.Persistence;
using PocketBuddy.Services;
using PocketBuddy.Services.Auth;
using PocketBuddy.Services.Finance;
using PocketBuddy.Services.Sync;

namespace PocketBuddy.Api.Tests;

public sealed class FinanceAndSyncApiTests : IClassFixture<FinanceAndSyncApiTests.FinanceWebApplicationFactory>
{
    private static readonly JsonSerializerOptions WireJsonOptions = CreateWireJsonOptions();

    private readonly FinanceWebApplicationFactory _factory;
    private readonly HttpClient _client;

    public FinanceAndSyncApiTests(FinanceWebApplicationFactory factory)
    {
        _factory = factory;
        _client = factory.CreateClient();
    }

    [Fact]
    public async Task UnauthorizedRequestsAreRejectedAcrossAllFinanceAndSyncEndpoints()
    {
        var endpoints = new (HttpMethod Method, string Path)[]
        {
            (HttpMethod.Get, "/api/accounts"),
            (HttpMethod.Get, "/api/categories"),
            (HttpMethod.Get, "/api/transactions"),
            (HttpMethod.Get, "/api/budgets"),
            (HttpMethod.Get, "/api/keyword-rules"),
            (HttpMethod.Get, "/api/profile"),
            (HttpMethod.Get, "/api/sync/pull"),
            (HttpMethod.Post, "/api/sync")
        };

        foreach (var (method, path) in endpoints)
        {
            using var req = new HttpRequestMessage(method, path);
            if (method == HttpMethod.Post)
            {
                req.Content = JsonContent.Create(new SyncRequest(), options: WireJsonOptions);
            }

            var response = await _client.SendAsync(req);
            Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
        }
    }

    [Fact]
    public async Task AccountsCategoriesBudgetsKeywordRulesAndProfileCrudLifecycleSucceeds()
    {
        var auth = await RegisterUserAsync("crud");
        try
        {
            // 1. Account CRUD + soft delete
            var createAccRes = await SendAuthedAsync(HttpMethod.Post, "/api/accounts", auth.AccessToken, new CreateAccountRequest(
                Id: null,
                Name: "Ví tiền mặt",
                Type: AccountType.Cash,
                InitialBalance: 2_500_000L,
                CurrencyCode: "vnd",
                IconKey: "wallet",
                ColorHex: 0xFF1F4E3D));
            Assert.Equal(HttpStatusCode.Created, createAccRes.StatusCode);
            var account = await ReadJsonAsync<AccountDto>(createAccRes);
            Assert.Equal("VND", account.CurrencyCode);
            Assert.Equal(2_500_000L, account.InitialBalance);

            var updateAccRes = await SendAuthedAsync(HttpMethod.Put, $"/api/accounts/{account.Id}", auth.AccessToken, new UpdateAccountRequest(
                Name: "Tiền mặt chính",
                Type: AccountType.Cash,
                InitialBalance: 3_000_000L,
                CurrencyCode: "VND",
                IconKey: "cash",
                ColorHex: 0xFF1F4E3D,
                LinkedPackageName: null,
                IsArchived: false));
            Assert.Equal(HttpStatusCode.OK, updateAccRes.StatusCode);
            var updatedAccount = await ReadJsonAsync<AccountDto>(updateAccRes);
            Assert.Equal("Tiền mặt chính", updatedAccount.Name);
            Assert.Equal(3_000_000L, updatedAccount.InitialBalance);

            // 2. Category CRUD
            var createCatRes = await SendAuthedAsync(HttpMethod.Post, "/api/categories", auth.AccessToken, new CreateCategoryRequest(
                Id: null,
                Name: "Ăn uống",
                Type: CategoryType.Expense,
                IconKey: "restaurant",
                ColorHex: 0xFFD97706,
                IsDefault: false,
                SortOrder: 1));
            Assert.Equal(HttpStatusCode.Created, createCatRes.StatusCode);
            var category = await ReadJsonAsync<CategoryDto>(createCatRes);

            // 3. Budget CRUD + unique active constraint (409) + recreate after soft delete
            var createBudgetRes = await SendAuthedAsync(HttpMethod.Post, "/api/budgets", auth.AccessToken, new CreateBudgetRequest(
                Id: null,
                CategoryId: category.Id,
                YearMonth: "2026-12",
                LimitAmount: 4_000_000L));
            Assert.Equal(HttpStatusCode.Created, createBudgetRes.StatusCode);
            var budget = await ReadJsonAsync<BudgetDto>(createBudgetRes);

            var dupBudgetRes = await SendAuthedAsync(HttpMethod.Post, "/api/budgets", auth.AccessToken, new CreateBudgetRequest(
                Id: null,
                CategoryId: category.Id,
                YearMonth: "2026-12",
                LimitAmount: 5_000_000L));
            Assert.Equal(HttpStatusCode.Conflict, dupBudgetRes.StatusCode);

            var updateBudgetRes = await SendAuthedAsync(HttpMethod.Put, $"/api/budgets/{budget.Id}", auth.AccessToken, new UpdateBudgetRequest(4_500_000L));
            Assert.Equal(HttpStatusCode.OK, updateBudgetRes.StatusCode);
            Assert.Equal(4_500_000L, (await ReadJsonAsync<BudgetDto>(updateBudgetRes)).LimitAmount);

            var deleteBudgetRes = await SendAuthedAsync(HttpMethod.Delete, $"/api/budgets/{budget.Id}", auth.AccessToken);
            Assert.Equal(HttpStatusCode.NoContent, deleteBudgetRes.StatusCode);

            // Recreating for same category + month succeeds because prior row is soft-deleted
            var recreateBudgetRes = await SendAuthedAsync(HttpMethod.Post, "/api/budgets", auth.AccessToken, new CreateBudgetRequest(
                Id: null,
                CategoryId: category.Id,
                YearMonth: "2026-12",
                LimitAmount: 3_500_000L));
            Assert.Equal(HttpStatusCode.Created, recreateBudgetRes.StatusCode);

            // 4. KeywordRule CRUD + normalization + duplicate check
            var createRuleRes = await SendAuthedAsync(HttpMethod.Post, "/api/keyword-rules", auth.AccessToken, new CreateKeywordRuleRequest(
                Id: null,
                Keyword: "  Highlands  ",
                CategoryId: category.Id,
                Type: TransactionType.Expense,
                UsageCount: 3));
            Assert.Equal(HttpStatusCode.Created, createRuleRes.StatusCode);
            var rule = await ReadJsonAsync<KeywordRuleDto>(createRuleRes);
            Assert.Equal("highlands", rule.Keyword);

            var dupRuleRes = await SendAuthedAsync(HttpMethod.Post, "/api/keyword-rules", auth.AccessToken, new CreateKeywordRuleRequest(
                Id: null,
                Keyword: "HIGHLANDS",
                CategoryId: category.Id,
                Type: TransactionType.Expense,
                UsageCount: 1));
            Assert.Equal(HttpStatusCode.Conflict, dupRuleRes.StatusCode);

            // 5. Profile GET & PUT
            var updateProfileRes = await SendAuthedAsync(HttpMethod.Put, "/api/profile", auth.AccessToken, new UpdateProfileRequest(
                DisplayName: "Pham Bao",
                BaseCurrency: "eur",
                CycleStartDay: 15));
            Assert.Equal(HttpStatusCode.OK, updateProfileRes.StatusCode);
            var profile = await ReadJsonAsync<UserProfileDto>(updateProfileRes);
            Assert.Equal("Pham Bao", profile.DisplayName);
            Assert.Equal("EUR", profile.BaseCurrency);
            Assert.Equal(15, profile.CycleStartDay);

            // 6. Soft-delete account -> hidden by default, visible with includeDeleted=true
            var deleteAccRes = await SendAuthedAsync(HttpMethod.Delete, $"/api/accounts/{account.Id}", auth.AccessToken);
            Assert.Equal(HttpStatusCode.NoContent, deleteAccRes.StatusCode);

            var getDeletedDefault = await SendAuthedAsync(HttpMethod.Get, $"/api/accounts/{account.Id}", auth.AccessToken);
            Assert.Equal(HttpStatusCode.NotFound, getDeletedDefault.StatusCode);

            var getDeletedExplicit = await SendAuthedAsync(HttpMethod.Get, $"/api/accounts/{account.Id}?includeDeleted=true", auth.AccessToken);
            Assert.Equal(HttpStatusCode.OK, getDeletedExplicit.StatusCode);
            Assert.True((await ReadJsonAsync<AccountDto>(getDeletedExplicit)).IsDeleted);
        }
        finally
        {
            await CleanupUserAsync(auth.User.Id);
        }
    }

    [Fact]
    public async Task TransactionsWithItemsTransfersAndFiltersWorkCorrectly()
    {
        var auth = await RegisterUserAsync("tx");
        try
        {
            var vndAccount = await ReadJsonAsync<AccountDto>(
                await SendAuthedAsync(HttpMethod.Post, "/api/accounts", auth.AccessToken, new CreateAccountRequest(
                    null, "Techcombank", AccountType.Bank, 10_000_000L, "VND")));

            var eurAccount = await ReadJsonAsync<AccountDto>(
                await SendAuthedAsync(HttpMethod.Post, "/api/accounts", auth.AccessToken, new CreateAccountRequest(
                    null, "BNP Paribas", AccountType.Bank, 50_000L, "EUR")));

            var shoppingCat = await ReadJsonAsync<CategoryDto>(
                await SendAuthedAsync(HttpMethod.Post, "/api/categories", auth.AccessToken, new CreateCategoryRequest(
                    null, "Mua sắm", CategoryType.Expense)));

            var item1Id = Guid.NewGuid();
            var item2Id = Guid.NewGuid();
            var item3Id = Guid.NewGuid();
            var txTime = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();

            // Create Expense with 2 OCR line items
            var createTxRes = await SendAuthedAsync(HttpMethod.Post, "/api/transactions", auth.AccessToken, new CreateTransactionRequest(
                Id: null,
                Type: TransactionType.Expense,
                Amount: 185_000L,
                CurrencyCode: "VND",
                AccountId: vndAccount.Id,
                ToAccountId: null,
                ToAmount: null,
                CategoryId: shoppingCat.Id,
                MerchantName: "WinMart+ Cầu Giấy",
                Note: "Hóa đơn siêu thị",
                TransactionTimeMillis: txTime,
                Source: TransactionSource.Ocr,
                Items:
                [
                    new TransactionItemRequest(item1Id, "Sữa tươi", 2, 35_000L, 70_000L),
                    new TransactionItemRequest(item2Id, "Bánh mì", 1, 115_000L, 115_000L)
                ]));
            Assert.Equal(HttpStatusCode.Created, createTxRes.StatusCode);
            var createdTx = await ReadJsonAsync<TransactionDto>(createTxRes);
            Assert.Equal(2, createdTx.Items.Count);
            Assert.Equal(TransactionSource.Ocr, createdTx.Source);

            // Update Expense: modify item1, drop item2 (soft-deleted), add item3
            var updateTxRes = await SendAuthedAsync(HttpMethod.Put, $"/api/transactions/{createdTx.Id}", auth.AccessToken, new UpdateTransactionRequest(
                Type: TransactionType.Expense,
                Amount: 120_000L,
                CurrencyCode: "VND",
                AccountId: vndAccount.Id,
                ToAccountId: null,
                ToAmount: null,
                CategoryId: shoppingCat.Id,
                MerchantName: "WinMart+ Cầu Giấy",
                Note: "Đã sửa món",
                TransactionTimeMillis: txTime,
                Source: TransactionSource.Ocr,
                Items:
                [
                    new TransactionItemRequest(item1Id, "Sữa tươi không đường", 2, 35_000L, 70_000L),
                    new TransactionItemRequest(item3Id, "Trứng gà", 1, 50_000L, 50_000L)
                ]));
            Assert.Equal(HttpStatusCode.OK, updateTxRes.StatusCode);
            var updatedTx = await ReadJsonAsync<TransactionDto>(updateTxRes);
            Assert.Equal(2, updatedTx.Items.Count);
            Assert.Contains(updatedTx.Items, i => i.Id == item1Id && i.ItemName == "Sữa tươi không đường");
            Assert.Contains(updatedTx.Items, i => i.Id == item3Id && i.ItemName == "Trứng gà");
            Assert.DoesNotContain(updatedTx.Items, i => i.Id == item2Id);

            // Cross-currency Transfer succeeds
            var transferRes = await SendAuthedAsync(HttpMethod.Post, "/api/transactions", auth.AccessToken, new CreateTransactionRequest(
                Id: null,
                Type: TransactionType.Transfer,
                Amount: 500_000L,
                CurrencyCode: "VND",
                AccountId: vndAccount.Id,
                ToAccountId: eurAccount.Id,
                ToAmount: 1_800L,
                CategoryId: null,
                MerchantName: null,
                Note: "Chuyển sang ví EUR",
                TransactionTimeMillis: txTime + 1000,
                Source: TransactionSource.Manual));
            Assert.Equal(HttpStatusCode.Created, transferRes.StatusCode);
            var transferTx = await ReadJsonAsync<TransactionDto>(transferRes);
            Assert.Equal(eurAccount.Id, transferTx.ToAccountId);
            Assert.Equal(1_800L, transferTx.ToAmount);

            // Invalid Transfer (same account) -> 400
            var selfTransferRes = await SendAuthedAsync(HttpMethod.Post, "/api/transactions", auth.AccessToken, new CreateTransactionRequest(
                Id: null,
                Type: TransactionType.Transfer,
                Amount: 100_000L,
                CurrencyCode: "VND",
                AccountId: vndAccount.Id,
                ToAccountId: vndAccount.Id,
                ToAmount: 100_000L,
                CategoryId: null,
                MerchantName: null,
                Note: null,
                TransactionTimeMillis: txTime));
            Assert.Equal(HttpStatusCode.BadRequest, selfTransferRes.StatusCode);

            // Filter by search & type
            var searchRes = await SendAuthedAsync(HttpMethod.Get, "/api/transactions?search=winmart&type=EXPENSE", auth.AccessToken);
            Assert.Equal(HttpStatusCode.OK, searchRes.StatusCode);
            var filtered = await ReadJsonAsync<List<TransactionDto>>(searchRes);
            Assert.Single(filtered);
            Assert.Equal(createdTx.Id, filtered[0].Id);

            // Filter by destination account returns incoming transfer
            var eurTxRes = await SendAuthedAsync(HttpMethod.Get, $"/api/transactions?accountId={eurAccount.Id}", auth.AccessToken);
            var eurTxs = await ReadJsonAsync<List<TransactionDto>>(eurTxRes);
            Assert.Single(eurTxs);
            Assert.Equal(transferTx.Id, eurTxs[0].Id);

            // Delete cascades soft-delete to items
            var deleteTxRes = await SendAuthedAsync(HttpMethod.Delete, $"/api/transactions/{createdTx.Id}", auth.AccessToken);
            Assert.Equal(HttpStatusCode.NoContent, deleteTxRes.StatusCode);

            using var scope = _factory.Services.CreateScope();
            var db = scope.ServiceProvider.GetRequiredService<ApplicationDbContext>();
            var remainingActiveItems = await db.TransactionItems
                .CountAsync(i => i.TransactionId == createdTx.Id && !i.IsDeleted);
            Assert.Equal(0, remainingActiveItems);
        }
        finally
        {
            await CleanupUserAsync(auth.User.Id);
        }
    }

    [Fact]
    public async Task StrictMultiTenantIsolationPreventsCrossUserAccessAndIdHijacking()
    {
        var userA = await RegisterUserAsync("tenantA");
        var userB = await RegisterUserAsync("tenantB");
        var sharedCatId = Guid.NewGuid();

        try
        {
            // Seed a shared system category (UserId == null) to verify read-only protection
            using (var scope = _factory.Services.CreateScope())
            {
                var db = scope.ServiceProvider.GetRequiredService<ApplicationDbContext>();
                db.Categories.Add(new Category
                {
                    Id = sharedCatId,
                    UserId = null,
                    Name = "Shared System Food",
                    Type = CategoryType.Expense,
                    IconKey = "restaurant",
                    ColorHex = 0xFF1F4E3D,
                    IsDefault = true,
                    SortOrder = 0,
                    UpdatedAt = DateTimeOffset.FromUnixTimeMilliseconds(DateTimeOffset.UtcNow.ToUnixTimeMilliseconds()),
                    IsDeleted = false
                });
                await db.SaveChangesAsync();
            }

            // User A creates an account and a custom category
            var accA = await ReadJsonAsync<AccountDto>(
                await SendAuthedAsync(HttpMethod.Post, "/api/accounts", userA.AccessToken, new CreateAccountRequest(
                    null, "Ví riêng của A", AccountType.Cash, 1_000_000L, "VND")));
            var catA = await ReadJsonAsync<CategoryDto>(
                await SendAuthedAsync(HttpMethod.Post, "/api/categories", userA.AccessToken, new CreateCategoryRequest(
                    null, "Danh mục riêng A", CategoryType.Expense)));

            // User B cannot view, modify, or delete User A's account
            Assert.Equal(HttpStatusCode.NotFound, (await SendAuthedAsync(HttpMethod.Get, $"/api/accounts/{accA.Id}", userB.AccessToken)).StatusCode);
            Assert.Equal(HttpStatusCode.NotFound, (await SendAuthedAsync(HttpMethod.Put, $"/api/accounts/{accA.Id}", userB.AccessToken,
                new UpdateAccountRequest("Hacked", AccountType.Cash, 0, "VND", "wallet", 0, null, false))).StatusCode);
            Assert.Equal(HttpStatusCode.NotFound, (await SendAuthedAsync(HttpMethod.Delete, $"/api/accounts/{accA.Id}", userB.AccessToken)).StatusCode);

            // User B cannot create a transaction referencing User A's account
            var crossTxRes = await SendAuthedAsync(HttpMethod.Post, "/api/transactions", userB.AccessToken, new CreateTransactionRequest(
                null, TransactionType.Expense, 50_000L, "VND", accA.Id, null, null, sharedCatId, "Sneaky", null,
                DateTimeOffset.UtcNow.ToUnixTimeMilliseconds()));
            Assert.Equal(HttpStatusCode.BadRequest, crossTxRes.StatusCode);

            // User B cannot overwrite User A's UUID via POST (409) or via Sync (rejected cleanly)
            var hijackPostRes = await SendAuthedAsync(HttpMethod.Post, "/api/accounts", userB.AccessToken, new CreateAccountRequest(
                accA.Id, "Hijack Attempt", AccountType.Cash, 999L, "VND"));
            Assert.Equal(HttpStatusCode.Conflict, hijackPostRes.StatusCode);

            var hijackSyncRes = await SendAuthedAsync(HttpMethod.Post, "/api/sync", userB.AccessToken, new SyncRequest(
                Accounts:
                [
                    new SyncAccountItem(
                        accA.Id, "Hijack Sync", AccountType.Cash, 0L, "VND", "wallet", 0xFF1F4E3D, null, false,
                        DateTimeOffset.UtcNow.ToUnixTimeMilliseconds(), DateTimeOffset.UtcNow.AddHours(1), false)
                ],
                Categories:
                [
                    new SyncCategoryItem(
                        catA.Id, "Hijack Cat", CategoryType.Expense, "category", 0xFF1F4E3D, false, 1,
                        DateTimeOffset.UtcNow.AddHours(1), false)
                ]));
            Assert.Equal(HttpStatusCode.OK, hijackSyncRes.StatusCode);
            var hijackSync = await ReadJsonAsync<SyncResponse>(hijackSyncRes);
            Assert.Equal(0, hijackSync.Summary.AcceptedCount);
            Assert.Equal(2, hijackSync.Summary.RejectedCount);

            // Verify User A's account is completely untouched
            var verifyAccA = await ReadJsonAsync<AccountDto>(
                await SendAuthedAsync(HttpMethod.Get, $"/api/accounts/{accA.Id}", userA.AccessToken));
            Assert.Equal("Ví riêng của A", verifyAccA.Name);
            Assert.Equal(1_000_000L, verifyAccA.InitialBalance);

            // Shared system category is readable by User B, but modifying/deleting it returns 403 Forbidden
            Assert.Equal(HttpStatusCode.OK, (await SendAuthedAsync(HttpMethod.Get, $"/api/categories/{sharedCatId}", userB.AccessToken)).StatusCode);
            Assert.Equal(HttpStatusCode.Forbidden, (await SendAuthedAsync(HttpMethod.Put, $"/api/categories/{sharedCatId}", userB.AccessToken,
                new UpdateCategoryRequest("Renamed", CategoryType.Expense, "food", 0, true, 0))).StatusCode);
            Assert.Equal(HttpStatusCode.Forbidden, (await SendAuthedAsync(HttpMethod.Delete, $"/api/categories/{sharedCatId}", userB.AccessToken)).StatusCode);
        }
        finally
        {
            await CleanupUserAsync(userA.User.Id);
            await CleanupUserAsync(userB.User.Id);

            using var scope = _factory.Services.CreateScope();
            var db = scope.ServiceProvider.GetRequiredService<ApplicationDbContext>();
            var sharedCat = await db.Categories.FirstOrDefaultAsync(c => c.Id == sharedCatId);
            if (sharedCat is not null)
            {
                db.Categories.Remove(sharedCat);
                await db.SaveChangesAsync();
            }
        }
    }

    [Fact]
    public async Task TwoWayOfflineSyncSupportsTopologicalPushDeltaPullSoftDeleteAndLwwConflicts()
    {
        var auth = await RegisterUserAsync("sync");
        try
        {
            var catId = Guid.NewGuid();
            var cashId = Guid.NewGuid();
            var bankId = Guid.NewGuid();
            var expenseTxId = Guid.NewGuid();
            var transferTxId = Guid.NewGuid();
            var lineItem1Id = Guid.NewGuid();
            var lineItem2Id = Guid.NewGuid();
            var budget1Id = Guid.NewGuid();
            var ruleId = Guid.NewGuid();
            var baseMillis = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
            var t0 = DateTimeOffset.FromUnixTimeMilliseconds(baseMillis);

            // 1. Device 1 performs initial offline batch push (all dependent entities in ONE request)
            var push1Res = await SendAuthedAsync(HttpMethod.Post, "/api/sync", auth.AccessToken, new SyncRequest(
                LastSyncedAt: null,
                Profile: new SyncProfilePayload("Bao Android", "VND", 10),
                Categories:
                [
                    new SyncCategoryItem(catId, "Ăn uống", CategoryType.Expense, "restaurant", 0xFFD97706, true, 1, t0, false)
                ],
                Accounts:
                [
                    new SyncAccountItem(cashId, "Tiền mặt", AccountType.Cash, 1_500_000L, "VND", "wallet", 0xFF1F4E3D, null, false, baseMillis, t0, false),
                    new SyncAccountItem(bankId, "Revolut EUR", AccountType.Bank, 25_000L, "EUR", "bank", 0xFF2563EB, "com.revolut.revolut", false, baseMillis, t0, false)
                ],
                Transactions:
                [
                    new SyncTransactionItem(
                        expenseTxId, TransactionType.Expense, 95_000L, "VND", cashId, null, null, catId,
                        "Phở Thìn", "Ăn sáng", baseMillis, TransactionSource.Ocr, baseMillis, t0, false,
                        [
                            new SyncTransactionLineItem(lineItem1Id, "Phở bò", 1, 65_000L, 65_000L, t0, false),
                            new SyncTransactionLineItem(lineItem2Id, "Quẩy + trà đá", 1, 30_000L, 30_000L, t0, false)
                        ]),
                    new SyncTransactionItem(
                        transferTxId, TransactionType.Transfer, 280_000L, "VND", cashId, bankId, 1_000L, null,
                        null, "Đổi tiền EUR", baseMillis + 500, TransactionSource.Manual, baseMillis, t0, false)
                ],
                Budgets:
                [
                    new SyncBudgetItem(budget1Id, catId, "2026-12", 3_000_000L, t0, false)
                ],
                KeywordRules:
                [
                    new SyncKeywordRuleItem(ruleId, "Phở Thìn", catId, TransactionType.Expense, 2, t0, false)
                ]));

            Assert.Equal(HttpStatusCode.OK, push1Res.StatusCode);
            var push1 = await ReadJsonAsync<SyncResponse>(push1Res);
            Assert.Equal(7, push1.Summary.AcceptedCount);
            Assert.Equal(0, push1.Summary.RejectedCount);
            Assert.Equal(0, push1.Summary.SkippedStaleCount);
            Assert.Equal("Bao Android", push1.Profile.DisplayName);
            Assert.Equal(10, push1.Profile.CycleStartDay);
            var cursorT1 = push1.ServerTimestamp;

            // 2. Device 2 does initial full pull (since = null)
            var pullFullRes = await SendAuthedAsync(HttpMethod.Get, "/api/sync/pull", auth.AccessToken);
            Assert.Equal(HttpStatusCode.OK, pullFullRes.StatusCode);
            var fullPull = await ReadJsonAsync<SyncResponse>(pullFullRes);
            Assert.Equal(2, fullPull.Changes.Accounts.Count);
            Assert.Contains(fullPull.Changes.Categories, c => c.Id == catId);
            Assert.Equal(2, fullPull.Changes.Transactions.Count);
            Assert.Equal(2, fullPull.Changes.Transactions.Single(t => t.Id == expenseTxId).Items.Count);
            Assert.Single(fullPull.Changes.Budgets);
            Assert.Single(fullPull.Changes.KeywordRules);

            // 3. Delta pull with cursorT1 returns ZERO redundant changes (verifies no sub-ms drift!)
            var deltaEmptyRes = await SendAuthedAsync(
                HttpMethod.Get,
                $"/api/sync/pull?since={Uri.EscapeDataString(cursorT1.ToString("O"))}",
                auth.AccessToken);
            Assert.Equal(HttpStatusCode.OK, deltaEmptyRes.StatusCode);
            var deltaEmpty = await ReadJsonAsync<SyncResponse>(deltaEmptyRes);
            Assert.Empty(deltaEmpty.Changes.Accounts);
            Assert.Empty(deltaEmpty.Changes.Transactions);
            Assert.Empty(deltaEmpty.Changes.Budgets);
            Assert.Empty(deltaEmpty.Changes.KeywordRules);

            // Ensure server clock advances by >= 15ms before Device 2 pushes newer edits
            await Task.Delay(15);

            // 4. Device 2 edits Cash balance, updates Expense with a brand-new line item, soft-deletes Transfer, and creates a conflicting newer Budget UUID for same (catId, 2026-12)
            var device2Time = DateTimeOffset.UtcNow.AddSeconds(10);
            var budget2Id = Guid.NewGuid();
            var lineItem3Id = Guid.NewGuid();
            var push2Res = await SendAuthedAsync(HttpMethod.Post, "/api/sync", auth.AccessToken, new SyncRequest(
                LastSyncedAt: cursorT1,
                Accounts:
                [
                    new SyncAccountItem(cashId, "Tiền mặt (Đã đối soát)", AccountType.Cash, 1_800_000L, "VND", "wallet", 0xFF1F4E3D, null, false, baseMillis, device2Time, false)
                ],
                Transactions:
                [
                    new SyncTransactionItem(
                        expenseTxId, TransactionType.Expense, 110_000L, "VND", cashId, null, null, catId,
                        "Phở Thìn", "Thêm trứng chần", baseMillis, TransactionSource.Ocr, baseMillis, device2Time, false,
                        [
                            new SyncTransactionLineItem(lineItem1Id, "Phở bò", 1, 65_000L, 65_000L, device2Time, false),
                            new SyncTransactionLineItem(lineItem3Id, "Trứng chần", 1, 45_000L, 45_000L, device2Time, false)
                        ]),
                    new SyncTransactionItem(
                        transferTxId, TransactionType.Transfer, 280_000L, "VND", cashId, bankId, 1_000L, null,
                        null, "Đổi tiền EUR", baseMillis + 500, TransactionSource.Manual, baseMillis, device2Time, true)
                ],
                Budgets:
                [
                    new SyncBudgetItem(budget2Id, catId, "2026-12", 4_200_000L, device2Time, false)
                ]));

            Assert.Equal(HttpStatusCode.OK, push2Res.StatusCode);
            var push2 = await ReadJsonAsync<SyncResponse>(push2Res);
            Assert.Equal(4, push2.Summary.AcceptedCount);
            Assert.Equal(0, push2.Summary.RejectedCount);

            // 5. Device 1 pushes a STALE edit to Cash (UpdatedAt < serverUpdatedAt) with LastSyncedAt = cursorT1
            var staleTime = cursorT1.AddSeconds(-30);
            var pushStaleRes = await SendAuthedAsync(HttpMethod.Post, "/api/sync", auth.AccessToken, new SyncRequest(
                LastSyncedAt: cursorT1,
                Accounts:
                [
                    new SyncAccountItem(cashId, "Tiền mặt CŨ", AccountType.Cash, 1_111_111L, "VND", "wallet", 0xFF1F4E3D, null, false, baseMillis, staleTime, false)
                ]));

            Assert.Equal(HttpStatusCode.OK, pushStaleRes.StatusCode);
            var pushStale = await ReadJsonAsync<SyncResponse>(pushStaleRes);
            Assert.Equal(0, pushStale.Summary.AcceptedCount);
            Assert.Equal(1, pushStale.Summary.SkippedStaleCount);

            // Device 1 MUST receive Device 2's winning account, soft-deleted transfer tombstone, and converged budgets!
            var pulledCash = Assert.Single(pushStale.Changes.Accounts, a => a.Id == cashId);
            Assert.Equal("Tiền mặt (Đã đối soát)", pulledCash.Name);
            Assert.Equal(1_800_000L, pulledCash.InitialBalance);

            var pulledExpense = Assert.Single(pushStale.Changes.Transactions, t => t.Id == expenseTxId);
            Assert.Equal(110_000L, pulledExpense.Amount);
            Assert.Equal(2, pulledExpense.Items.Count);
            Assert.Contains(pulledExpense.Items, i => i.Id == lineItem3Id && i.ItemName == "Trứng chần");
            Assert.DoesNotContain(pulledExpense.Items, i => i.Id == lineItem2Id);

            var pulledTransfer = Assert.Single(pushStale.Changes.Transactions, t => t.Id == transferTxId);
            Assert.True(pulledTransfer.IsDeleted);

            var oldBudgetTombstone = Assert.Single(pushStale.Changes.Budgets, b => b.Id == budget1Id);
            Assert.True(oldBudgetTombstone.IsDeleted);
            var winningBudget = Assert.Single(pushStale.Changes.Budgets, b => b.Id == budget2Id);
            Assert.False(winningBudget.IsDeleted);
            Assert.Equal(4_200_000L, winningBudget.LimitAmount);
        }
        finally
        {
            await CleanupUserAsync(auth.User.Id);
        }
    }

    private async Task<AuthResponse> RegisterUserAsync(string prefix)
    {
        var email = $"{prefix}_{Guid.NewGuid():N}@pocketbuddy.test";
        var res = await _client.PostAsJsonAsync("/api/auth/register", new RegisterRequest(
            Email: email,
            Password: "Password123",
            DisplayName: $"User {prefix}",
            BaseCurrency: "VND",
            CycleStartDay: 1), WireJsonOptions);

        Assert.Equal(HttpStatusCode.Created, res.StatusCode);
        return await ReadJsonAsync<AuthResponse>(res);
    }

    private async Task<HttpResponseMessage> SendAuthedAsync(
        HttpMethod method,
        string path,
        string accessToken,
        object? payload = null)
    {
        using var req = new HttpRequestMessage(method, path);
        req.Headers.Authorization = new AuthenticationHeaderValue("Bearer", accessToken);
        if (payload is not null)
        {
            req.Content = JsonContent.Create(payload, options: WireJsonOptions);
        }

        return await _client.SendAsync(req);
    }

    private static async Task<T> ReadJsonAsync<T>(HttpResponseMessage response)
    {
        var body = await response.Content.ReadFromJsonAsync<T>(WireJsonOptions);
        Assert.NotNull(body);
        return body!;
    }

    private async Task CleanupUserAsync(string userId)
    {
        using var scope = _factory.Services.CreateScope();
        var db = scope.ServiceProvider.GetRequiredService<ApplicationDbContext>();

        // Delete child tables in FK-safe order (DeleteBehavior.Restrict on UserId)
        var txs = await db.Transactions.Where(t => t.UserId == userId).ToListAsync();
        db.Transactions.RemoveRange(txs);

        var budgets = await db.Budgets.Where(b => b.UserId == userId).ToListAsync();
        db.Budgets.RemoveRange(budgets);

        var rules = await db.KeywordRules.Where(k => k.UserId == userId).ToListAsync();
        db.KeywordRules.RemoveRange(rules);

        var accounts = await db.Accounts.Where(a => a.UserId == userId).ToListAsync();
        db.Accounts.RemoveRange(accounts);

        var categories = await db.Categories.Where(c => c.UserId == userId).ToListAsync();
        db.Categories.RemoveRange(categories);

        await db.SaveChangesAsync();

        var user = await db.Users.FirstOrDefaultAsync(u => u.Id == userId);
        if (user is not null)
        {
            db.Users.Remove(user);
            await db.SaveChangesAsync();
        }
    }

    private static JsonSerializerOptions CreateWireJsonOptions()
    {
        var options = new JsonSerializerOptions(JsonSerializerDefaults.Web);
        options.Converters.Add(new JsonStringEnumConverter(JsonNamingPolicy.SnakeCaseUpper));
        return options;
    }

    public sealed class FinanceWebApplicationFactory : WebApplicationFactory<Program>
    {
        protected override void ConfigureWebHost(IWebHostBuilder builder)
        {
            var connectionString = Environment.GetEnvironmentVariable("ConnectionStrings__DefaultConnection")
                ?? "Host=127.0.0.1;Port=5433;Database=pocketbuddy;Username=pocketbuddy;Password=pocketbuddy_dev";

            builder.ConfigureAppConfiguration((_, config) =>
            {
                config.AddInMemoryCollection(new Dictionary<string, string?>
                {
                    ["ConnectionStrings:DefaultConnection"] = connectionString,
                    ["Database:AutoMigrate"] = "true",
                    ["Jwt:Issuer"] = "PocketBuddy.Tests",
                    ["Jwt:Audience"] = "PocketBuddy.Clients",
                    ["Jwt:SigningKey"] = "PocketBuddy_Test_Signing_Key_At_Least_32_Chars_Long!",
                    ["Jwt:AccessTokenMinutes"] = "15",
                    ["Jwt:RefreshTokenDays"] = "7"
                });
            });
        }
    }
}
