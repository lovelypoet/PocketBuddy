using Microsoft.EntityFrameworkCore;
using PocketBuddy.Domain.Entities;
using PocketBuddy.Domain.Enums;
using PocketBuddy.Repository.Persistence;
using PocketBuddy.Services.Common;

namespace PocketBuddy.Services.Finance;

public sealed record TransactionQuery(
    Guid? AccountId = null,
    Guid? CategoryId = null,
    TransactionType? Type = null,
    long? FromMillis = null,
    long? ToMillis = null,
    string? Search = null,
    bool IncludeDeleted = false,
    int Limit = 200,
    int Offset = 0);

public interface ITransactionService
{
    Task<IReadOnlyList<TransactionDto>> GetAllAsync(
        string userId,
        TransactionQuery query,
        CancellationToken cancellationToken = default);

    Task<ServiceResult<TransactionDto>> GetByIdAsync(
        string userId,
        Guid id,
        bool includeDeleted = false,
        CancellationToken cancellationToken = default);

    Task<ServiceResult<TransactionDto>> CreateAsync(
        string userId,
        CreateTransactionRequest request,
        CancellationToken cancellationToken = default);

    Task<ServiceResult<TransactionDto>> UpdateAsync(
        string userId,
        Guid id,
        UpdateTransactionRequest request,
        CancellationToken cancellationToken = default);

    Task<ServiceResult> DeleteAsync(
        string userId,
        Guid id,
        CancellationToken cancellationToken = default);
}

public sealed class TransactionService(ApplicationDbContext dbContext) : ITransactionService
{
    public async Task<IReadOnlyList<TransactionDto>> GetAllAsync(
        string userId,
        TransactionQuery query,
        CancellationToken cancellationToken = default)
    {
        var dbQuery = dbContext.Transactions
            .AsNoTracking()
            .Include(t => t.Items)
            .Where(t => t.UserId == userId);

        if (!query.IncludeDeleted)
        {
            dbQuery = dbQuery.Where(t => !t.IsDeleted);
        }

        if (query.AccountId.HasValue)
        {
            var accountId = query.AccountId.Value;
            dbQuery = dbQuery.Where(t => t.AccountId == accountId || t.ToAccountId == accountId);
        }

        if (query.CategoryId.HasValue)
        {
            var categoryId = query.CategoryId.Value;
            dbQuery = dbQuery.Where(t => t.CategoryId == categoryId);
        }

        if (query.Type.HasValue)
        {
            var type = query.Type.Value;
            dbQuery = dbQuery.Where(t => t.Type == type);
        }

        if (query.FromMillis.HasValue)
        {
            var from = query.FromMillis.Value;
            dbQuery = dbQuery.Where(t => t.TransactionTimeMillis >= from);
        }

        if (query.ToMillis.HasValue)
        {
            var to = query.ToMillis.Value;
            dbQuery = dbQuery.Where(t => t.TransactionTimeMillis <= to);
        }

        if (!string.IsNullOrWhiteSpace(query.Search))
        {
            var term = query.Search.Trim().ToLower();
            dbQuery = dbQuery.Where(t =>
                (t.MerchantName != null && t.MerchantName.ToLower().Contains(term))
                || (t.Note != null && t.Note.ToLower().Contains(term)));
        }

        var limit = Math.Clamp(query.Limit <= 0 ? 200 : query.Limit, 1, 500);
        var offset = Math.Max(0, query.Offset);

        var transactions = await dbQuery
            .OrderByDescending(t => t.TransactionTimeMillis)
            .ThenByDescending(t => t.CreatedAt)
            .Skip(offset)
            .Take(limit)
            .ToListAsync(cancellationToken);

        return transactions.Select(t => t.ToDto()).ToList();
    }

    public async Task<ServiceResult<TransactionDto>> GetByIdAsync(
        string userId,
        Guid id,
        bool includeDeleted = false,
        CancellationToken cancellationToken = default)
    {
        var transaction = await dbContext.Transactions
            .AsNoTracking()
            .Include(t => t.Items)
            .FirstOrDefaultAsync(
                t => t.Id == id && t.UserId == userId && (includeDeleted || !t.IsDeleted),
                cancellationToken);

        return transaction is null
            ? ServiceResult<TransactionDto>.Fail(404, "Transaction not found.")
            : ServiceResult<TransactionDto>.Ok(transaction.ToDto());
    }

    public async Task<ServiceResult<TransactionDto>> CreateAsync(
        string userId,
        CreateTransactionRequest request,
        CancellationToken cancellationToken = default)
    {
        if (request.Id == Guid.Empty)
        {
            return ServiceResult<TransactionDto>.Fail(400, "Transaction ID cannot be empty.");
        }

        var currencyCode = request.CurrencyCode.Trim().ToUpperInvariant();
        if (string.IsNullOrWhiteSpace(currencyCode))
        {
            return ServiceResult<TransactionDto>.Fail(400, "Currency code is required.");
        }

        var validationError = await ValidateReferencesAsync(
            userId,
            request.Type,
            request.AccountId,
            request.ToAccountId,
            request.CategoryId,
            cancellationToken);

        if (validationError is not null)
        {
            return ServiceResult<TransactionDto>.Fail(400, validationError);
        }

        var id = request.Id ?? Guid.NewGuid();
        if (await dbContext.Transactions.AnyAsync(t => t.Id == id, cancellationToken))
        {
            return ServiceResult<TransactionDto>.Fail(409, "A transaction with this ID already exists.");
        }

        var now = DateTimeOffset.FromUnixTimeMilliseconds(DateTimeOffset.UtcNow.ToUnixTimeMilliseconds());
        var itemResult = await BuildNewItemsAsync(id, request.Items, now, cancellationToken);
        if (!itemResult.Succeeded)
        {
            return ServiceResult<TransactionDto>.Fail(itemResult.StatusCode, itemResult.Error!);
        }

        var entity = new Transaction
        {
            Id = id,
            UserId = userId,
            Type = request.Type,
            Amount = request.Amount,
            CurrencyCode = currencyCode,
            AccountId = request.AccountId,
            ToAccountId = request.Type == TransactionType.Transfer ? request.ToAccountId : null,
            ToAmount = request.Type == TransactionType.Transfer ? request.ToAmount : null,
            CategoryId = request.Type == TransactionType.Transfer ? null : request.CategoryId,
            MerchantName = NormalizeOptional(request.MerchantName),
            Note = NormalizeOptional(request.Note),
            TransactionTimeMillis = request.TransactionTimeMillis > 0
                ? request.TransactionTimeMillis
                : now.ToUnixTimeMilliseconds(),
            Source = request.Source,
            CreatedAt = now.ToUnixTimeMilliseconds(),
            UpdatedAt = now,
            IsDeleted = false,
            Items = itemResult.Data!
        };

        dbContext.Transactions.Add(entity);
        await dbContext.SaveChangesAsync(cancellationToken);

        return ServiceResult<TransactionDto>.Ok(entity.ToDto(), 201);
    }

    public async Task<ServiceResult<TransactionDto>> UpdateAsync(
        string userId,
        Guid id,
        UpdateTransactionRequest request,
        CancellationToken cancellationToken = default)
    {
        var currencyCode = request.CurrencyCode.Trim().ToUpperInvariant();
        if (string.IsNullOrWhiteSpace(currencyCode))
        {
            return ServiceResult<TransactionDto>.Fail(400, "Currency code is required.");
        }

        var entity = await dbContext.Transactions
            .Include(t => t.Items)
            .FirstOrDefaultAsync(t => t.Id == id && t.UserId == userId && !t.IsDeleted, cancellationToken);

        if (entity is null)
        {
            return ServiceResult<TransactionDto>.Fail(404, "Transaction not found.");
        }

        var validationError = await ValidateReferencesAsync(
            userId,
            request.Type,
            request.AccountId,
            request.ToAccountId,
            request.CategoryId,
            cancellationToken);

        if (validationError is not null)
        {
            return ServiceResult<TransactionDto>.Fail(400, validationError);
        }

        var now = DateTimeOffset.FromUnixTimeMilliseconds(DateTimeOffset.UtcNow.ToUnixTimeMilliseconds());

        if (request.Items is not null)
        {
            var reconcileError = await ReconcileItemsAsync(entity, request.Items, now, cancellationToken);
            if (reconcileError is not null)
            {
                return ServiceResult<TransactionDto>.Fail(reconcileError.StatusCode, reconcileError.Error!);
            }
        }

        entity.Type = request.Type;
        entity.Amount = request.Amount;
        entity.CurrencyCode = currencyCode;
        entity.AccountId = request.AccountId;
        entity.ToAccountId = request.Type == TransactionType.Transfer ? request.ToAccountId : null;
        entity.ToAmount = request.Type == TransactionType.Transfer ? request.ToAmount : null;
        entity.CategoryId = request.Type == TransactionType.Transfer ? null : request.CategoryId;
        entity.MerchantName = NormalizeOptional(request.MerchantName);
        entity.Note = NormalizeOptional(request.Note);
        entity.TransactionTimeMillis = request.TransactionTimeMillis > 0
            ? request.TransactionTimeMillis
            : entity.TransactionTimeMillis;
        entity.Source = request.Source;
        entity.UpdatedAt = now;

        await dbContext.SaveChangesAsync(cancellationToken);

        return ServiceResult<TransactionDto>.Ok(entity.ToDto());
    }

    public async Task<ServiceResult> DeleteAsync(
        string userId,
        Guid id,
        CancellationToken cancellationToken = default)
    {
        var entity = await dbContext.Transactions
            .Include(t => t.Items)
            .FirstOrDefaultAsync(t => t.Id == id && t.UserId == userId && !t.IsDeleted, cancellationToken);

        if (entity is null)
        {
            return ServiceResult.Fail(404, "Transaction not found.");
        }

        var now = DateTimeOffset.FromUnixTimeMilliseconds(DateTimeOffset.UtcNow.ToUnixTimeMilliseconds());
        entity.IsDeleted = true;
        entity.UpdatedAt = now;

        foreach (var item in entity.Items)
        {
            if (!item.IsDeleted)
            {
                item.IsDeleted = true;
                item.UpdatedAt = now;
            }
        }

        await dbContext.SaveChangesAsync(cancellationToken);

        return ServiceResult.NoContent();
    }

    private async Task<string?> ValidateReferencesAsync(
        string userId,
        TransactionType type,
        Guid accountId,
        Guid? toAccountId,
        Guid? categoryId,
        CancellationToken cancellationToken)
    {
        var sourceAccountValid = await dbContext.Accounts.AnyAsync(
            a => a.Id == accountId && a.UserId == userId && !a.IsDeleted,
            cancellationToken);

        if (!sourceAccountValid)
        {
            return "Source account not found.";
        }

        if (type == TransactionType.Transfer)
        {
            if (!toAccountId.HasValue || toAccountId.Value == Guid.Empty)
            {
                return "Destination account is required for transfer transactions.";
            }

            if (toAccountId.Value == accountId)
            {
                return "Destination account must be different from source account.";
            }

            var destinationAccountValid = await dbContext.Accounts.AnyAsync(
                a => a.Id == toAccountId.Value && a.UserId == userId && !a.IsDeleted,
                cancellationToken);

            if (!destinationAccountValid)
            {
                return "Destination account not found.";
            }
        }
        else
        {
            if (toAccountId.HasValue)
            {
                return "Destination account is only allowed for transfer transactions.";
            }

            if (categoryId.HasValue)
            {
                var categoryValid = await dbContext.Categories.AnyAsync(
                    c => c.Id == categoryId.Value && !c.IsDeleted && (c.UserId == null || c.UserId == userId),
                    cancellationToken);

                if (!categoryValid)
                {
                    return "Category not found.";
                }
            }
        }

        return null;
    }

    private async Task<ServiceResult<List<TransactionItem>>> BuildNewItemsAsync(
        Guid transactionId,
        IReadOnlyList<TransactionItemRequest>? requests,
        DateTimeOffset now,
        CancellationToken cancellationToken)
    {
        var result = new List<TransactionItem>();
        if (requests is null || requests.Count == 0)
        {
            return ServiceResult<List<TransactionItem>>.Ok(result);
        }

        var seenIds = new HashSet<Guid>();
        foreach (var itemReq in requests)
        {
            if (itemReq.Id == Guid.Empty)
            {
                return ServiceResult<List<TransactionItem>>.Fail(400, "Transaction item ID cannot be empty.");
            }

            var itemName = itemReq.ItemName.Trim();
            if (string.IsNullOrWhiteSpace(itemName))
            {
                return ServiceResult<List<TransactionItem>>.Fail(400, "Transaction item name is required.");
            }

            var itemId = itemReq.Id ?? Guid.NewGuid();
            if (!seenIds.Add(itemId))
            {
                return ServiceResult<List<TransactionItem>>.Fail(400, "Duplicate transaction item IDs in request.");
            }

            result.Add(new TransactionItem
            {
                Id = itemId,
                TransactionId = transactionId,
                ItemName = itemName,
                Quantity = itemReq.Quantity,
                UnitPrice = itemReq.UnitPrice,
                LineTotal = itemReq.LineTotal,
                UpdatedAt = now,
                IsDeleted = false
            });
        }

        var existingItemIds = await dbContext.TransactionItems
            .Where(i => seenIds.Contains(i.Id))
            .Select(i => i.Id)
            .ToListAsync(cancellationToken);

        if (existingItemIds.Count > 0)
        {
            return ServiceResult<List<TransactionItem>>.Fail(409, "One or more transaction item IDs already exist.");
        }

        return ServiceResult<List<TransactionItem>>.Ok(result);
    }

    private async Task<ServiceResult?> ReconcileItemsAsync(
        Transaction entity,
        IReadOnlyList<TransactionItemRequest> requests,
        DateTimeOffset now,
        CancellationToken cancellationToken)
    {
        var existingById = entity.Items.ToDictionary(i => i.Id);
        var retainedIds = new HashSet<Guid>();
        var newItemIds = new HashSet<Guid>();

        foreach (var itemReq in requests)
        {
            if (itemReq.Id == Guid.Empty)
            {
                return ServiceResult.Fail(400, "Transaction item ID cannot be empty.");
            }

            var itemName = itemReq.ItemName.Trim();
            if (string.IsNullOrWhiteSpace(itemName))
            {
                return ServiceResult.Fail(400, "Transaction item name is required.");
            }

            var itemId = itemReq.Id ?? Guid.NewGuid();
            if (!retainedIds.Add(itemId))
            {
                return ServiceResult.Fail(400, "Duplicate transaction item IDs in request.");
            }

            if (existingById.TryGetValue(itemId, out var existing))
            {
                existing.ItemName = itemName;
                existing.Quantity = itemReq.Quantity;
                existing.UnitPrice = itemReq.UnitPrice;
                existing.LineTotal = itemReq.LineTotal;
                existing.IsDeleted = false;
                existing.UpdatedAt = now;
            }
            else
            {
                newItemIds.Add(itemId);
                var newItem = new TransactionItem
                {
                    Id = itemId,
                    TransactionId = entity.Id,
                    ItemName = itemName,
                    Quantity = itemReq.Quantity,
                    UnitPrice = itemReq.UnitPrice,
                    LineTotal = itemReq.LineTotal,
                    UpdatedAt = now,
                    IsDeleted = false
                };
                dbContext.TransactionItems.Add(newItem);
                if (!entity.Items.Contains(newItem))
                {
                    entity.Items.Add(newItem);
                }
            }
        }

        if (newItemIds.Count > 0)
        {
            var foreignCollision = await dbContext.TransactionItems
                .AnyAsync(i => newItemIds.Contains(i.Id) && i.TransactionId != entity.Id, cancellationToken);

            if (foreignCollision)
            {
                return ServiceResult.Fail(409, "One or more transaction item IDs belong to another transaction.");
            }
        }

        foreach (var existing in existingById.Values)
        {
            if (!retainedIds.Contains(existing.Id) && !existing.IsDeleted)
            {
                existing.IsDeleted = true;
                existing.UpdatedAt = now;
            }
        }

        return null;
    }

    private static string? NormalizeOptional(string? value) =>
        string.IsNullOrWhiteSpace(value) ? null : value.Trim();
}
