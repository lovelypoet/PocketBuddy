using Microsoft.EntityFrameworkCore;
using PocketBuddy.Domain.Entities;
using PocketBuddy.Repository.Persistence;
using PocketBuddy.Services.Common;

namespace PocketBuddy.Services.Finance;

public interface IAccountService
{
    Task<IReadOnlyList<AccountDto>> GetAllAsync(
        string userId,
        bool includeArchived = false,
        bool includeDeleted = false,
        CancellationToken cancellationToken = default);

    Task<ServiceResult<AccountDto>> GetByIdAsync(
        string userId,
        Guid id,
        bool includeDeleted = false,
        CancellationToken cancellationToken = default);

    Task<ServiceResult<AccountDto>> CreateAsync(
        string userId,
        CreateAccountRequest request,
        CancellationToken cancellationToken = default);

    Task<ServiceResult<AccountDto>> UpdateAsync(
        string userId,
        Guid id,
        UpdateAccountRequest request,
        CancellationToken cancellationToken = default);

    Task<ServiceResult> DeleteAsync(
        string userId,
        Guid id,
        CancellationToken cancellationToken = default);
}

public sealed class AccountService(ApplicationDbContext dbContext) : IAccountService
{
    public async Task<IReadOnlyList<AccountDto>> GetAllAsync(
        string userId,
        bool includeArchived = false,
        bool includeDeleted = false,
        CancellationToken cancellationToken = default)
    {
        var query = dbContext.Accounts
            .AsNoTracking()
            .Where(a => a.UserId == userId);

        if (!includeDeleted)
        {
            query = query.Where(a => !a.IsDeleted);
        }

        if (!includeArchived)
        {
            query = query.Where(a => !a.IsArchived);
        }

        var accounts = await query
            .OrderBy(a => a.IsArchived)
            .ThenBy(a => a.CreatedAt)
            .ThenBy(a => a.Name)
            .ToListAsync(cancellationToken);

        return accounts.Select(a => a.ToDto()).ToList();
    }

    public async Task<ServiceResult<AccountDto>> GetByIdAsync(
        string userId,
        Guid id,
        bool includeDeleted = false,
        CancellationToken cancellationToken = default)
    {
        var account = await dbContext.Accounts
            .AsNoTracking()
            .FirstOrDefaultAsync(
                a => a.Id == id && a.UserId == userId && (includeDeleted || !a.IsDeleted),
                cancellationToken);

        return account is null
            ? ServiceResult<AccountDto>.Fail(404, "Account not found.")
            : ServiceResult<AccountDto>.Ok(account.ToDto());
    }

    public async Task<ServiceResult<AccountDto>> CreateAsync(
        string userId,
        CreateAccountRequest request,
        CancellationToken cancellationToken = default)
    {
        if (request.Id == Guid.Empty)
        {
            return ServiceResult<AccountDto>.Fail(400, "Account ID cannot be empty.");
        }

        var name = request.Name.Trim();
        if (string.IsNullOrWhiteSpace(name))
        {
            return ServiceResult<AccountDto>.Fail(400, "Account name is required.");
        }

        var currencyCode = request.CurrencyCode.Trim().ToUpperInvariant();
        if (string.IsNullOrWhiteSpace(currencyCode))
        {
            return ServiceResult<AccountDto>.Fail(400, "Currency code is required.");
        }

        var id = request.Id ?? Guid.NewGuid();
        var exists = await dbContext.Accounts.AnyAsync(a => a.Id == id, cancellationToken);
        if (exists)
        {
            return ServiceResult<AccountDto>.Fail(409, "An account with this ID already exists.");
        }

        var now = UtcClock.NowMillis();
        var entity = new Account
        {
            Id = id,
            UserId = userId,
            Name = name,
            Type = request.Type,
            InitialBalance = request.InitialBalance,
            CurrencyCode = currencyCode,
            IconKey = string.IsNullOrWhiteSpace(request.IconKey) ? "wallet" : request.IconKey.Trim(),
            ColorHex = request.ColorHex,
            LinkedPackageName = string.IsNullOrWhiteSpace(request.LinkedPackageName)
                ? null
                : request.LinkedPackageName.Trim(),
            IsArchived = false,
            CreatedAt = now.ToUnixTimeMilliseconds(),
            UpdatedAt = now,
            IsDeleted = false
        };

        dbContext.Accounts.Add(entity);
        await dbContext.SaveChangesAsync(cancellationToken);

        return ServiceResult<AccountDto>.Ok(entity.ToDto(), 201);
    }

    public async Task<ServiceResult<AccountDto>> UpdateAsync(
        string userId,
        Guid id,
        UpdateAccountRequest request,
        CancellationToken cancellationToken = default)
    {
        var name = request.Name.Trim();
        if (string.IsNullOrWhiteSpace(name))
        {
            return ServiceResult<AccountDto>.Fail(400, "Account name is required.");
        }

        var currencyCode = request.CurrencyCode.Trim().ToUpperInvariant();
        if (string.IsNullOrWhiteSpace(currencyCode))
        {
            return ServiceResult<AccountDto>.Fail(400, "Currency code is required.");
        }

        var entity = await dbContext.Accounts
            .FirstOrDefaultAsync(a => a.Id == id && a.UserId == userId && !a.IsDeleted, cancellationToken);

        if (entity is null)
        {
            return ServiceResult<AccountDto>.Fail(404, "Account not found.");
        }

        entity.Name = name;
        entity.Type = request.Type;
        entity.InitialBalance = request.InitialBalance;
        entity.CurrencyCode = currencyCode;
        entity.IconKey = string.IsNullOrWhiteSpace(request.IconKey) ? "wallet" : request.IconKey.Trim();
        entity.ColorHex = request.ColorHex;
        entity.LinkedPackageName = string.IsNullOrWhiteSpace(request.LinkedPackageName)
            ? null
            : request.LinkedPackageName.Trim();
        entity.IsArchived = request.IsArchived;
        entity.UpdatedAt = UtcClock.NowMillis();

        await dbContext.SaveChangesAsync(cancellationToken);

        return ServiceResult<AccountDto>.Ok(entity.ToDto());
    }

    public async Task<ServiceResult> DeleteAsync(
        string userId,
        Guid id,
        CancellationToken cancellationToken = default)
    {
        var entity = await dbContext.Accounts
            .FirstOrDefaultAsync(a => a.Id == id && a.UserId == userId && !a.IsDeleted, cancellationToken);

        if (entity is null)
        {
            return ServiceResult.Fail(404, "Account not found.");
        }

        entity.IsDeleted = true;
        entity.UpdatedAt = UtcClock.NowMillis();
        await dbContext.SaveChangesAsync(cancellationToken);

        return ServiceResult.NoContent();
    }
}
