using Microsoft.AspNetCore.Identity;
using Microsoft.EntityFrameworkCore;
using PocketBuddy.Domain.Entities;
using PocketBuddy.Domain.Enums;
using PocketBuddy.Repository.Identity;
using PocketBuddy.Repository.Persistence;
using PocketBuddy.Services.Auth;
using PocketBuddy.Services.Common;

namespace PocketBuddy.Services.Sync;

public interface ISyncService
{
    Task<ServiceResult<SyncResponse>> SyncAsync(
        string userId,
        SyncRequest request,
        CancellationToken cancellationToken = default);

    Task<ServiceResult<SyncResponse>> PullAsync(
        string userId,
        DateTimeOffset? since,
        CancellationToken cancellationToken = default);
}

public sealed class SyncService(
    ApplicationDbContext dbContext,
    UserManager<ApplicationUser> userManager) : ISyncService
{
    public async Task<ServiceResult<SyncResponse>> SyncAsync(
        string userId,
        SyncRequest request,
        CancellationToken cancellationToken = default)
    {
        var user = await userManager.FindByIdAsync(userId);
        if (user is null)
        {
            return ServiceResult<SyncResponse>.Fail(404, "User not found.");
        }

        // Millisecond-precision UTC timestamp prevents sub-millisecond truncation drift between .NET and PostgreSQL.
        var serverNow = DateTimeOffset.FromUnixTimeMilliseconds(DateTimeOffset.UtcNow.ToUnixTimeMilliseconds());
        var stats = new SyncTracker();

        var isRelational = dbContext.Database.IsRelational();
        await using var dbTransaction = isRelational
            ? await dbContext.Database.BeginTransactionAsync(cancellationToken)
            : null;

        // Topological upsert order respecting PostgreSQL FK dependencies:
        // 1. Categories -> 2. Accounts -> 3. Transactions (+ Items) -> 4. Budgets -> 5. KeywordRules -> 6. Profile
        await ApplyCategoriesAsync(userId, request.Categories, serverNow, stats, cancellationToken);
        await ApplyAccountsAsync(userId, request.Accounts, serverNow, stats, cancellationToken);
        await dbContext.SaveChangesAsync(cancellationToken);

        await ApplyTransactionsAsync(userId, request.Transactions, serverNow, stats, cancellationToken);
        await dbContext.SaveChangesAsync(cancellationToken);

        await ApplyBudgetsAsync(userId, request.Budgets, serverNow, stats, cancellationToken);
        await ApplyKeywordRulesAsync(userId, request.KeywordRules, serverNow, stats, cancellationToken);
        await dbContext.SaveChangesAsync(cancellationToken);

        if (request.Profile is not null)
        {
            var baseCurrency = string.IsNullOrWhiteSpace(request.Profile.BaseCurrency)
                ? user.BaseCurrency
                : request.Profile.BaseCurrency.Trim().ToUpperInvariant();

            user.DisplayName = request.Profile.DisplayName?.Trim() ?? string.Empty;
            user.BaseCurrency = baseCurrency;
            user.CycleStartDay = Math.Clamp(request.Profile.CycleStartDay, 1, 28);
            var profileResult = await userManager.UpdateAsync(user);
            if (!profileResult.Succeeded)
            {
                if (dbTransaction is not null)
                {
                    await dbTransaction.RollbackAsync(cancellationToken);
                }

                var errors = string.Join(" ", profileResult.Errors.Select(e => e.Description));
                return ServiceResult<SyncResponse>.Fail(400, errors);
            }
        }

        if (dbTransaction is not null)
        {
            await dbTransaction.CommitAsync(cancellationToken);
        }

        var changes = await BuildPullChangesAsync(userId, request.LastSyncedAt, stats, cancellationToken);
        var response = new SyncResponse(
            ServerTimestamp: serverNow,
            Profile: user.ToProfileDto(),
            Changes: changes,
            Summary: stats.ToSummary());

        return ServiceResult<SyncResponse>.Ok(response);
    }

    public async Task<ServiceResult<SyncResponse>> PullAsync(
        string userId,
        DateTimeOffset? since,
        CancellationToken cancellationToken = default)
    {
        var user = await userManager.FindByIdAsync(userId);
        if (user is null)
        {
            return ServiceResult<SyncResponse>.Fail(404, "User not found.");
        }

        var serverNow = DateTimeOffset.FromUnixTimeMilliseconds(DateTimeOffset.UtcNow.ToUnixTimeMilliseconds());
        var emptyStats = new SyncTracker();
        var changes = await BuildPullChangesAsync(userId, since, emptyStats, cancellationToken);

        return ServiceResult<SyncResponse>.Ok(new SyncResponse(
            ServerTimestamp: serverNow,
            Profile: user.ToProfileDto(),
            Changes: changes,
            Summary: emptyStats.ToSummary()));
    }

    private async Task ApplyCategoriesAsync(
        string userId,
        IReadOnlyList<SyncCategoryItem>? items,
        DateTimeOffset serverNow,
        SyncTracker stats,
        CancellationToken cancellationToken)
    {
        if (items is null || items.Count == 0)
        {
            return;
        }

        var ids = items.Where(i => i.Id != Guid.Empty).Select(i => i.Id).Distinct().ToList();
        var existingMap = await dbContext.Categories
            .Where(c => ids.Contains(c.Id))
            .ToDictionaryAsync(c => c.Id, cancellationToken);

        foreach (var item in items)
        {
            if (item.Id == Guid.Empty)
            {
                stats.Reject("Category", item.Id, "Category ID cannot be empty.");
                continue;
            }

            var name = item.Name.Trim();
            if (string.IsNullOrWhiteSpace(name))
            {
                stats.Reject("Category", item.Id, "Category name is required.");
                continue;
            }

            if (existingMap.TryGetValue(item.Id, out var existing))
            {
                if (existing.UserId != userId)
                {
                    stats.Reject("Category", item.Id, "Category ID is not owned by the current user.");
                    continue;
                }

                if (IsStale(item.UpdatedAt, existing.UpdatedAt))
                {
                    stats.SkipStaleCategory(existing.Id);
                    continue;
                }

                existing.Name = name;
                existing.Type = item.Type;
                existing.IconKey = string.IsNullOrWhiteSpace(item.IconKey) ? "category" : item.IconKey.Trim();
                existing.ColorHex = item.ColorHex;
                existing.IsDefault = item.IsDefault;
                existing.SortOrder = item.SortOrder;
                existing.IsDeleted = item.IsDeleted;
                existing.UpdatedAt = serverNow;
                stats.Accept();
            }
            else
            {
                var created = new Category
                {
                    Id = item.Id,
                    UserId = userId,
                    Name = name,
                    Type = item.Type,
                    IconKey = string.IsNullOrWhiteSpace(item.IconKey) ? "category" : item.IconKey.Trim(),
                    ColorHex = item.ColorHex,
                    IsDefault = item.IsDefault,
                    SortOrder = item.SortOrder,
                    IsDeleted = item.IsDeleted,
                    UpdatedAt = serverNow
                };

                dbContext.Categories.Add(created);
                existingMap[created.Id] = created;
                stats.Accept();
            }
        }
    }

    private async Task ApplyAccountsAsync(
        string userId,
        IReadOnlyList<SyncAccountItem>? items,
        DateTimeOffset serverNow,
        SyncTracker stats,
        CancellationToken cancellationToken)
    {
        if (items is null || items.Count == 0)
        {
            return;
        }

        var ids = items.Where(i => i.Id != Guid.Empty).Select(i => i.Id).Distinct().ToList();
        var existingMap = await dbContext.Accounts
            .Where(a => ids.Contains(a.Id))
            .ToDictionaryAsync(a => a.Id, cancellationToken);

        foreach (var item in items)
        {
            if (item.Id == Guid.Empty)
            {
                stats.Reject("Account", item.Id, "Account ID cannot be empty.");
                continue;
            }

            var name = item.Name.Trim();
            var currencyCode = item.CurrencyCode.Trim().ToUpperInvariant();
            if (string.IsNullOrWhiteSpace(name) || string.IsNullOrWhiteSpace(currencyCode))
            {
                stats.Reject("Account", item.Id, "Account name and currency code are required.");
                continue;
            }

            if (existingMap.TryGetValue(item.Id, out var existing))
            {
                if (existing.UserId != userId)
                {
                    stats.Reject("Account", item.Id, "Account ID is not owned by the current user.");
                    continue;
                }

                if (IsStale(item.UpdatedAt, existing.UpdatedAt))
                {
                    stats.SkipStaleAccount(existing.Id);
                    continue;
                }

                existing.Name = name;
                existing.Type = item.Type;
                existing.InitialBalance = item.InitialBalance;
                existing.CurrencyCode = currencyCode;
                existing.IconKey = string.IsNullOrWhiteSpace(item.IconKey) ? "wallet" : item.IconKey.Trim();
                existing.ColorHex = item.ColorHex;
                existing.LinkedPackageName = NormalizeOptional(item.LinkedPackageName);
                existing.IsArchived = item.IsArchived;
                existing.IsDeleted = item.IsDeleted;
                existing.UpdatedAt = serverNow;
                stats.Accept();
            }
            else
            {
                var created = new Account
                {
                    Id = item.Id,
                    UserId = userId,
                    Name = name,
                    Type = item.Type,
                    InitialBalance = item.InitialBalance,
                    CurrencyCode = currencyCode,
                    IconKey = string.IsNullOrWhiteSpace(item.IconKey) ? "wallet" : item.IconKey.Trim(),
                    ColorHex = item.ColorHex,
                    LinkedPackageName = NormalizeOptional(item.LinkedPackageName),
                    IsArchived = item.IsArchived,
                    CreatedAt = item.CreatedAt > 0 ? item.CreatedAt : serverNow.ToUnixTimeMilliseconds(),
                    UpdatedAt = serverNow,
                    IsDeleted = item.IsDeleted
                };

                dbContext.Accounts.Add(created);
                existingMap[created.Id] = created;
                stats.Accept();
            }
        }
    }

    private async Task ApplyTransactionsAsync(
        string userId,
        IReadOnlyList<SyncTransactionItem>? items,
        DateTimeOffset serverNow,
        SyncTracker stats,
        CancellationToken cancellationToken)
    {
        if (items is null || items.Count == 0)
        {
            return;
        }

        var ids = items.Where(i => i.Id != Guid.Empty).Select(i => i.Id).Distinct().ToList();
        var existingMap = await dbContext.Transactions
            .Include(t => t.Items)
            .Where(t => ids.Contains(t.Id))
            .ToDictionaryAsync(t => t.Id, cancellationToken);

        var ownedAccountIds = await dbContext.Accounts
            .AsNoTracking()
            .Where(a => a.UserId == userId)
            .Select(a => a.Id)
            .ToHashSetAsync(cancellationToken);

        var accessibleCategoryIds = await dbContext.Categories
            .AsNoTracking()
            .Where(c => c.UserId == null || c.UserId == userId)
            .Select(c => c.Id)
            .ToHashSetAsync(cancellationToken);

        var incomingLineItemIds = items
            .Where(t => t.Items is not null)
            .SelectMany(t => t.Items!)
            .Where(li => li.Id != Guid.Empty)
            .Select(li => li.Id)
            .Distinct()
            .ToList();

        var existingLineItemOwners = incomingLineItemIds.Count == 0
            ? new Dictionary<Guid, Guid>()
            : await dbContext.TransactionItems
                .AsNoTracking()
                .Where(li => incomingLineItemIds.Contains(li.Id))
                .ToDictionaryAsync(li => li.Id, li => li.TransactionId, cancellationToken);

        foreach (var item in items)
        {
            if (item.Id == Guid.Empty)
            {
                stats.Reject("Transaction", item.Id, "Transaction ID cannot be empty.");
                continue;
            }

            if (item.Amount <= 0)
            {
                stats.Reject("Transaction", item.Id, "Transaction amount must be positive.");
                continue;
            }

            var currencyCode = item.CurrencyCode.Trim().ToUpperInvariant();
            if (string.IsNullOrWhiteSpace(currencyCode))
            {
                stats.Reject("Transaction", item.Id, "Currency code is required.");
                continue;
            }

            if (!ownedAccountIds.Contains(item.AccountId))
            {
                stats.Reject("Transaction", item.Id, "Source account does not exist for this user.");
                continue;
            }

            if (item.Type == TransactionType.Transfer)
            {
                if (!item.ToAccountId.HasValue
                    || item.ToAccountId.Value == item.AccountId
                    || !ownedAccountIds.Contains(item.ToAccountId.Value))
                {
                    stats.Reject("Transaction", item.Id, "Transfer requires a distinct valid destination account.");
                    continue;
                }
            }
            else
            {
                if (item.ToAccountId.HasValue)
                {
                    stats.Reject("Transaction", item.Id, "Destination account is only allowed for transfers.");
                    continue;
                }

                if (item.CategoryId.HasValue && !accessibleCategoryIds.Contains(item.CategoryId.Value))
                {
                    stats.Reject("Transaction", item.Id, "Referenced category does not exist for this user.");
                    continue;
                }
            }

            if (existingMap.TryGetValue(item.Id, out var existing))
            {
                if (existing.UserId != userId)
                {
                    stats.Reject("Transaction", item.Id, "Transaction ID is not owned by the current user.");
                    continue;
                }

                if (IsStale(item.UpdatedAt, existing.UpdatedAt))
                {
                    stats.SkipStaleTransaction(existing.Id);
                    continue;
                }

                if (!ValidateIncomingLineItems(item.Id, item.Items, existingLineItemOwners, out var itemError))
                {
                    stats.Reject("Transaction", item.Id, itemError!);
                    continue;
                }

                existing.Type = item.Type;
                existing.Amount = item.Amount;
                existing.CurrencyCode = currencyCode;
                existing.AccountId = item.AccountId;
                existing.ToAccountId = item.Type == TransactionType.Transfer ? item.ToAccountId : null;
                existing.ToAmount = item.Type == TransactionType.Transfer ? item.ToAmount : null;
                existing.CategoryId = item.Type == TransactionType.Transfer ? null : item.CategoryId;
                existing.MerchantName = NormalizeOptional(item.MerchantName);
                existing.Note = NormalizeOptional(item.Note);
                existing.TransactionTimeMillis = item.TransactionTimeMillis > 0
                    ? item.TransactionTimeMillis
                    : existing.TransactionTimeMillis;
                existing.Source = item.Source;
                existing.IsDeleted = item.IsDeleted;
                existing.UpdatedAt = serverNow;

                ApplyLineItems(existing, item.Items, item.IsDeleted, serverNow, existingLineItemOwners, isNewParent: false);
                stats.Accept();
            }
            else
            {
                if (!ValidateIncomingLineItems(item.Id, item.Items, existingLineItemOwners, out var itemError))
                {
                    stats.Reject("Transaction", item.Id, itemError!);
                    continue;
                }

                var created = new Transaction
                {
                    Id = item.Id,
                    UserId = userId,
                    Type = item.Type,
                    Amount = item.Amount,
                    CurrencyCode = currencyCode,
                    AccountId = item.AccountId,
                    ToAccountId = item.Type == TransactionType.Transfer ? item.ToAccountId : null,
                    ToAmount = item.Type == TransactionType.Transfer ? item.ToAmount : null,
                    CategoryId = item.Type == TransactionType.Transfer ? null : item.CategoryId,
                    MerchantName = NormalizeOptional(item.MerchantName),
                    Note = NormalizeOptional(item.Note),
                    TransactionTimeMillis = item.TransactionTimeMillis > 0
                        ? item.TransactionTimeMillis
                        : serverNow.ToUnixTimeMilliseconds(),
                    Source = item.Source,
                    CreatedAt = item.CreatedAt > 0 ? item.CreatedAt : serverNow.ToUnixTimeMilliseconds(),
                    UpdatedAt = serverNow,
                    IsDeleted = item.IsDeleted
                };

                ApplyLineItems(created, item.Items, item.IsDeleted, serverNow, existingLineItemOwners, isNewParent: true);
                dbContext.Transactions.Add(created);
                existingMap[created.Id] = created;
                stats.Accept();
            }
        }
    }

    private static bool ValidateIncomingLineItems(
        Guid transactionId,
        IReadOnlyList<SyncTransactionLineItem>? lineItems,
        Dictionary<Guid, Guid> existingLineItemOwners,
        out string? error)
    {
        error = null;
        if (lineItems is null || lineItems.Count == 0)
        {
            return true;
        }

        var seen = new HashSet<Guid>();
        foreach (var li in lineItems)
        {
            if (li.Id == Guid.Empty)
            {
                error = "Transaction item ID cannot be empty.";
                return false;
            }

            if (string.IsNullOrWhiteSpace(li.ItemName))
            {
                error = "Transaction item name is required.";
                return false;
            }

            if (!seen.Add(li.Id))
            {
                error = "Duplicate transaction item IDs in sync payload.";
                return false;
            }

            if (existingLineItemOwners.TryGetValue(li.Id, out var ownerTxId) && ownerTxId != transactionId)
            {
                error = "Transaction item ID belongs to another transaction.";
                return false;
            }
        }

        return true;
    }

    private void ApplyLineItems(
        Transaction entity,
        IReadOnlyList<SyncTransactionLineItem>? incomingItems,
        bool parentDeleted,
        DateTimeOffset serverNow,
        Dictionary<Guid, Guid> existingLineItemOwners,
        bool isNewParent)
    {
        if (parentDeleted)
        {
            foreach (var existingItem in entity.Items)
            {
                existingItem.IsDeleted = true;
                existingItem.UpdatedAt = serverNow;
            }

            return;
        }

        if (incomingItems is null)
        {
            return;
        }

        var existingById = entity.Items.ToDictionary(i => i.Id);
        var touchedIds = new HashSet<Guid>();

        foreach (var li in incomingItems)
        {
            touchedIds.Add(li.Id);
            if (existingById.TryGetValue(li.Id, out var existingItem))
            {
                if (!IsStale(li.UpdatedAt, existingItem.UpdatedAt))
                {
                    existingItem.ItemName = li.ItemName.Trim();
                    existingItem.Quantity = li.Quantity;
                    existingItem.UnitPrice = li.UnitPrice;
                    existingItem.LineTotal = li.LineTotal;
                    existingItem.IsDeleted = li.IsDeleted;
                    existingItem.UpdatedAt = serverNow;
                }
            }
            else
            {
                var newItem = new TransactionItem
                {
                    Id = li.Id,
                    TransactionId = entity.Id,
                    ItemName = li.ItemName.Trim(),
                    Quantity = li.Quantity,
                    UnitPrice = li.UnitPrice,
                    LineTotal = li.LineTotal,
                    IsDeleted = li.IsDeleted,
                    UpdatedAt = serverNow
                };

                if (!isNewParent)
                {
                    dbContext.TransactionItems.Add(newItem);
                }

                if (!entity.Items.Contains(newItem))
                {
                    entity.Items.Add(newItem);
                }
                existingLineItemOwners[li.Id] = entity.Id;
            }
        }

        // Soft-delete existing items removed on the client side when client sends authoritative item list
        foreach (var existingItem in existingById.Values)
        {
            if (!touchedIds.Contains(existingItem.Id) && !existingItem.IsDeleted)
            {
                existingItem.IsDeleted = true;
                existingItem.UpdatedAt = serverNow;
            }
        }
    }

    private async Task ApplyBudgetsAsync(
        string userId,
        IReadOnlyList<SyncBudgetItem>? items,
        DateTimeOffset serverNow,
        SyncTracker stats,
        CancellationToken cancellationToken)
    {
        if (items is null || items.Count == 0)
        {
            return;
        }

        var ids = items.Where(i => i.Id != Guid.Empty).Select(i => i.Id).Distinct().ToList();
        var existingById = await dbContext.Budgets
            .Where(b => ids.Contains(b.Id))
            .ToDictionaryAsync(b => b.Id, cancellationToken);

        var userActiveBudgets = await dbContext.Budgets
            .Where(b => b.UserId == userId && !b.IsDeleted)
            .ToListAsync(cancellationToken);

        var activeByKey = userActiveBudgets.ToDictionary(b => (b.CategoryId, b.YearMonth));

        var accessibleCategoryIds = await dbContext.Categories
            .AsNoTracking()
            .Where(c => c.UserId == null || c.UserId == userId)
            .Select(c => c.Id)
            .ToHashSetAsync(cancellationToken);

        foreach (var item in items)
        {
            if (item.Id == Guid.Empty)
            {
                stats.Reject("Budget", item.Id, "Budget ID cannot be empty.");
                continue;
            }

            if (item.LimitAmount <= 0)
            {
                stats.Reject("Budget", item.Id, "Budget limit amount must be positive.");
                continue;
            }

            var yearMonth = item.YearMonth.Trim();
            if (!accessibleCategoryIds.Contains(item.CategoryId))
            {
                stats.Reject("Budget", item.Id, "Referenced category does not exist for this user.");
                continue;
            }

            if (existingById.TryGetValue(item.Id, out var existing))
            {
                if (existing.UserId != userId)
                {
                    stats.Reject("Budget", item.Id, "Budget ID is not owned by the current user.");
                    continue;
                }

                if (IsStale(item.UpdatedAt, existing.UpdatedAt))
                {
                    stats.SkipStaleBudget(existing.Id);
                    continue;
                }

                // Resolve active unique constraint (UserId, CategoryId, YearMonth) if reviving or changing key
                var key = (item.CategoryId, yearMonth);
                if (!item.IsDeleted
                    && activeByKey.TryGetValue(key, out var conflicting)
                    && conflicting.Id != existing.Id)
                {
                    if (IsStale(item.UpdatedAt, conflicting.UpdatedAt))
                    {
                        stats.SkipStaleBudget(conflicting.Id);
                        continue;
                    }

                    conflicting.IsDeleted = true;
                    conflicting.UpdatedAt = serverNow;
                    activeByKey.Remove(key);
                    await dbContext.SaveChangesAsync(cancellationToken);
                }

                var oldKey = (existing.CategoryId, existing.YearMonth);
                if (!existing.IsDeleted && activeByKey.TryGetValue(oldKey, out var oldTracked) && oldTracked.Id == existing.Id)
                {
                    activeByKey.Remove(oldKey);
                }

                existing.CategoryId = item.CategoryId;
                existing.YearMonth = yearMonth;
                existing.LimitAmount = item.LimitAmount;
                existing.IsDeleted = item.IsDeleted;
                existing.UpdatedAt = serverNow;

                if (!existing.IsDeleted)
                {
                    activeByKey[key] = existing;
                }

                stats.Accept();
            }
            else
            {
                var key = (item.CategoryId, yearMonth);
                if (!item.IsDeleted && activeByKey.TryGetValue(key, out var conflicting))
                {
                    if (IsStale(item.UpdatedAt, conflicting.UpdatedAt))
                    {
                        stats.SkipStaleBudget(conflicting.Id);
                        continue;
                    }

                    // Incoming record is newer: soft-delete older duplicate key so all devices converge cleanly
                    conflicting.IsDeleted = true;
                    conflicting.UpdatedAt = serverNow;
                    activeByKey.Remove(key);
                    await dbContext.SaveChangesAsync(cancellationToken);
                }

                var created = new Budget
                {
                    Id = item.Id,
                    UserId = userId,
                    CategoryId = item.CategoryId,
                    YearMonth = yearMonth,
                    LimitAmount = item.LimitAmount,
                    IsDeleted = item.IsDeleted,
                    UpdatedAt = serverNow
                };

                dbContext.Budgets.Add(created);
                existingById[created.Id] = created;
                if (!created.IsDeleted)
                {
                    activeByKey[key] = created;
                }

                stats.Accept();
            }
        }
    }

    private async Task ApplyKeywordRulesAsync(
        string userId,
        IReadOnlyList<SyncKeywordRuleItem>? items,
        DateTimeOffset serverNow,
        SyncTracker stats,
        CancellationToken cancellationToken)
    {
        if (items is null || items.Count == 0)
        {
            return;
        }

        var ids = items.Where(i => i.Id != Guid.Empty).Select(i => i.Id).Distinct().ToList();
        var existingById = await dbContext.KeywordRules
            .Where(k => ids.Contains(k.Id))
            .ToDictionaryAsync(k => k.Id, cancellationToken);

        var userActiveRules = await dbContext.KeywordRules
            .Where(k => k.UserId == userId && !k.IsDeleted)
            .ToListAsync(cancellationToken);

        var activeByKey = userActiveRules.ToDictionary(k => (k.Keyword, k.Type));

        var accessibleCategoryIds = await dbContext.Categories
            .AsNoTracking()
            .Where(c => c.UserId == null || c.UserId == userId)
            .Select(c => c.Id)
            .ToHashSetAsync(cancellationToken);

        foreach (var item in items)
        {
            if (item.Id == Guid.Empty)
            {
                stats.Reject("KeywordRule", item.Id, "KeywordRule ID cannot be empty.");
                continue;
            }

            var keyword = item.Keyword.Trim().ToLowerInvariant();
            if (string.IsNullOrWhiteSpace(keyword))
            {
                stats.Reject("KeywordRule", item.Id, "Keyword is required.");
                continue;
            }

            if (!accessibleCategoryIds.Contains(item.CategoryId))
            {
                stats.Reject("KeywordRule", item.Id, "Referenced category does not exist for this user.");
                continue;
            }

            if (existingById.TryGetValue(item.Id, out var existing))
            {
                if (existing.UserId != userId)
                {
                    stats.Reject("KeywordRule", item.Id, "KeywordRule ID is not owned by the current user.");
                    continue;
                }

                if (IsStale(item.UpdatedAt, existing.UpdatedAt))
                {
                    stats.SkipStaleKeywordRule(existing.Id);
                    continue;
                }

                var key = (keyword, item.Type);
                if (!item.IsDeleted
                    && activeByKey.TryGetValue(key, out var conflicting)
                    && conflicting.Id != existing.Id)
                {
                    if (IsStale(item.UpdatedAt, conflicting.UpdatedAt))
                    {
                        stats.SkipStaleKeywordRule(conflicting.Id);
                        continue;
                    }

                    conflicting.IsDeleted = true;
                    conflicting.UpdatedAt = serverNow;
                    activeByKey.Remove(key);
                    await dbContext.SaveChangesAsync(cancellationToken);
                }

                var oldKey = (existing.Keyword, existing.Type);
                if (!existing.IsDeleted && activeByKey.TryGetValue(oldKey, out var oldTracked) && oldTracked.Id == existing.Id)
                {
                    activeByKey.Remove(oldKey);
                }

                existing.Keyword = keyword;
                existing.CategoryId = item.CategoryId;
                existing.Type = item.Type;
                existing.UsageCount = Math.Max(1, item.UsageCount);
                existing.IsDeleted = item.IsDeleted;
                existing.UpdatedAt = serverNow;

                if (!existing.IsDeleted)
                {
                    activeByKey[key] = existing;
                }

                stats.Accept();
            }
            else
            {
                var key = (keyword, item.Type);
                if (!item.IsDeleted && activeByKey.TryGetValue(key, out var conflicting))
                {
                    if (IsStale(item.UpdatedAt, conflicting.UpdatedAt))
                    {
                        stats.SkipStaleKeywordRule(conflicting.Id);
                        continue;
                    }

                    conflicting.IsDeleted = true;
                    conflicting.UpdatedAt = serverNow;
                    activeByKey.Remove(key);
                    await dbContext.SaveChangesAsync(cancellationToken);
                }

                var created = new KeywordRule
                {
                    Id = item.Id,
                    UserId = userId,
                    Keyword = keyword,
                    CategoryId = item.CategoryId,
                    Type = item.Type,
                    UsageCount = Math.Max(1, item.UsageCount),
                    IsDeleted = item.IsDeleted,
                    UpdatedAt = serverNow
                };

                dbContext.KeywordRules.Add(created);
                existingById[created.Id] = created;
                if (!created.IsDeleted)
                {
                    activeByKey[key] = created;
                }

                stats.Accept();
            }
        }
    }

    private async Task<SyncChangesDto> BuildPullChangesAsync(
        string userId,
        DateTimeOffset? lastSyncedAt,
        SyncTracker stats,
        CancellationToken cancellationToken)
    {
        var isInitialSync = !lastSyncedAt.HasValue;
        var cursor = lastSyncedAt.GetValueOrDefault();

        // Notice: When pulling deltas (lastSyncedAt != null), we include tombstones (IsDeleted = true)
        // AND explicitly include any server-winning records from stale conflicts so the client always converges.
        var accountsQuery = dbContext.Accounts.AsNoTracking().Where(a => a.UserId == userId);
        accountsQuery = isInitialSync
            ? accountsQuery.Where(a => !a.IsDeleted)
            : accountsQuery.Where(a => a.UpdatedAt > cursor || stats.StaleAccountIds.Contains(a.Id));

        var categoriesQuery = dbContext.Categories.AsNoTracking().Where(c => c.UserId == null || c.UserId == userId);
        categoriesQuery = isInitialSync
            ? categoriesQuery.Where(c => !c.IsDeleted)
            : categoriesQuery.Where(c => c.UpdatedAt > cursor || stats.StaleCategoryIds.Contains(c.Id));

        var transactionsQuery = dbContext.Transactions
            .AsNoTracking()
            .Include(t => t.Items)
            .Where(t => t.UserId == userId);
        transactionsQuery = isInitialSync
            ? transactionsQuery.Where(t => !t.IsDeleted)
            : transactionsQuery.Where(t => t.UpdatedAt > cursor || stats.StaleTransactionIds.Contains(t.Id));

        var budgetsQuery = dbContext.Budgets.AsNoTracking().Where(b => b.UserId == userId);
        budgetsQuery = isInitialSync
            ? budgetsQuery.Where(b => !b.IsDeleted)
            : budgetsQuery.Where(b => b.UpdatedAt > cursor || stats.StaleBudgetIds.Contains(b.Id));

        var rulesQuery = dbContext.KeywordRules.AsNoTracking().Where(k => k.UserId == userId);
        rulesQuery = isInitialSync
            ? rulesQuery.Where(k => !k.IsDeleted)
            : rulesQuery.Where(k => k.UpdatedAt > cursor || stats.StaleKeywordRuleIds.Contains(k.Id));

        var accounts = await accountsQuery.OrderBy(a => a.UpdatedAt).ToListAsync(cancellationToken);
        var categories = await categoriesQuery.OrderBy(c => c.SortOrder).ThenBy(c => c.UpdatedAt).ToListAsync(cancellationToken);
        var transactions = await transactionsQuery.OrderBy(t => t.UpdatedAt).ToListAsync(cancellationToken);
        var budgets = await budgetsQuery.OrderBy(b => b.UpdatedAt).ToListAsync(cancellationToken);
        var rules = await rulesQuery.OrderBy(k => k.UpdatedAt).ToListAsync(cancellationToken);

        return new SyncChangesDto(
            Accounts: accounts.Select(a => a.ToDto()).ToList(),
            Categories: categories.Select(c => c.ToDto()).ToList(),
            Transactions: transactions.Select(t => t.ToDto()).ToList(),
            Budgets: budgets.Select(b => b.ToDto()).ToList(),
            KeywordRules: rules.Select(k => k.ToDto()).ToList());
    }

    private static bool IsStale(DateTimeOffset incomingUpdatedAt, DateTimeOffset existingUpdatedAt) =>
        incomingUpdatedAt != default && incomingUpdatedAt < existingUpdatedAt;

    private static string? NormalizeOptional(string? value) =>
        string.IsNullOrWhiteSpace(value) ? null : value.Trim();

    private sealed class SyncTracker
    {
        public int Accepted { get; private set; }
        public int SkippedStale { get; private set; }
        public List<SyncRejectionDto> Rejections { get; } = [];

        public HashSet<Guid> StaleAccountIds { get; } = [];
        public HashSet<Guid> StaleCategoryIds { get; } = [];
        public HashSet<Guid> StaleTransactionIds { get; } = [];
        public HashSet<Guid> StaleBudgetIds { get; } = [];
        public HashSet<Guid> StaleKeywordRuleIds { get; } = [];

        public void Accept() => Accepted++;

        public void Reject(string entityType, Guid id, string reason) =>
            Rejections.Add(new SyncRejectionDto(entityType, id, reason));

        public void SkipStaleAccount(Guid id) { SkippedStale++; StaleAccountIds.Add(id); }
        public void SkipStaleCategory(Guid id) { SkippedStale++; StaleCategoryIds.Add(id); }
        public void SkipStaleTransaction(Guid id) { SkippedStale++; StaleTransactionIds.Add(id); }
        public void SkipStaleBudget(Guid id) { SkippedStale++; StaleBudgetIds.Add(id); }
        public void SkipStaleKeywordRule(Guid id) { SkippedStale++; StaleKeywordRuleIds.Add(id); }

        public SyncSummaryDto ToSummary() => new(Accepted, SkippedStale, Rejections.Count, Rejections);
    }
}
