using Microsoft.EntityFrameworkCore;
using PocketBuddy.Domain.Entities;
using PocketBuddy.Repository.Persistence;
using PocketBuddy.Services.Common;

namespace PocketBuddy.Services.Finance;

public interface IKeywordRuleService
{
    Task<IReadOnlyList<KeywordRuleDto>> GetAllAsync(
        string userId,
        bool includeDeleted = false,
        CancellationToken cancellationToken = default);

    Task<ServiceResult<KeywordRuleDto>> GetByIdAsync(
        string userId,
        Guid id,
        bool includeDeleted = false,
        CancellationToken cancellationToken = default);

    Task<ServiceResult<KeywordRuleDto>> CreateAsync(
        string userId,
        CreateKeywordRuleRequest request,
        CancellationToken cancellationToken = default);

    Task<ServiceResult<KeywordRuleDto>> UpdateAsync(
        string userId,
        Guid id,
        UpdateKeywordRuleRequest request,
        CancellationToken cancellationToken = default);

    Task<ServiceResult> DeleteAsync(
        string userId,
        Guid id,
        CancellationToken cancellationToken = default);
}

public sealed class KeywordRuleService(ApplicationDbContext dbContext) : IKeywordRuleService
{
    public async Task<IReadOnlyList<KeywordRuleDto>> GetAllAsync(
        string userId,
        bool includeDeleted = false,
        CancellationToken cancellationToken = default)
    {
        var query = dbContext.KeywordRules
            .AsNoTracking()
            .Where(k => k.UserId == userId);

        if (!includeDeleted)
        {
            query = query.Where(k => !k.IsDeleted);
        }

        var rules = await query
            .OrderByDescending(k => k.UsageCount)
            .ThenBy(k => k.Keyword)
            .ToListAsync(cancellationToken);

        return rules.Select(k => k.ToDto()).ToList();
    }

    public async Task<ServiceResult<KeywordRuleDto>> GetByIdAsync(
        string userId,
        Guid id,
        bool includeDeleted = false,
        CancellationToken cancellationToken = default)
    {
        var rule = await dbContext.KeywordRules
            .AsNoTracking()
            .FirstOrDefaultAsync(
                k => k.Id == id && k.UserId == userId && (includeDeleted || !k.IsDeleted),
                cancellationToken);

        return rule is null
            ? ServiceResult<KeywordRuleDto>.Fail(404, "Keyword rule not found.")
            : ServiceResult<KeywordRuleDto>.Ok(rule.ToDto());
    }

    public async Task<ServiceResult<KeywordRuleDto>> CreateAsync(
        string userId,
        CreateKeywordRuleRequest request,
        CancellationToken cancellationToken = default)
    {
        if (request.Id == Guid.Empty)
        {
            return ServiceResult<KeywordRuleDto>.Fail(400, "Keyword rule ID cannot be empty.");
        }

        var keyword = request.Keyword.Trim().ToLowerInvariant();
        if (string.IsNullOrWhiteSpace(keyword))
        {
            return ServiceResult<KeywordRuleDto>.Fail(400, "Keyword is required.");
        }

        var categoryValid = await dbContext.Categories.AnyAsync(
            c => c.Id == request.CategoryId && !c.IsDeleted && (c.UserId == null || c.UserId == userId),
            cancellationToken);

        if (!categoryValid)
        {
            return ServiceResult<KeywordRuleDto>.Fail(400, "Category not found.");
        }

        var id = request.Id ?? Guid.NewGuid();
        if (await dbContext.KeywordRules.AnyAsync(k => k.Id == id, cancellationToken))
        {
            return ServiceResult<KeywordRuleDto>.Fail(409, "A keyword rule with this ID already exists.");
        }

        var duplicateActive = await dbContext.KeywordRules.AnyAsync(
            k => k.UserId == userId && k.Keyword == keyword && k.Type == request.Type && !k.IsDeleted,
            cancellationToken);

        if (duplicateActive)
        {
            return ServiceResult<KeywordRuleDto>.Fail(
                409,
                "An active keyword rule already exists for this keyword and transaction type.");
        }

        var entity = new KeywordRule
        {
            Id = id,
            UserId = userId,
            Keyword = keyword,
            CategoryId = request.CategoryId,
            Type = request.Type,
            UsageCount = Math.Max(1, request.UsageCount),
            UpdatedAt = UtcClock.NowMillis(),
            IsDeleted = false
        };

        dbContext.KeywordRules.Add(entity);
        await dbContext.SaveChangesAsync(cancellationToken);

        return ServiceResult<KeywordRuleDto>.Ok(entity.ToDto(), 201);
    }

    public async Task<ServiceResult<KeywordRuleDto>> UpdateAsync(
        string userId,
        Guid id,
        UpdateKeywordRuleRequest request,
        CancellationToken cancellationToken = default)
    {
        var keyword = request.Keyword.Trim().ToLowerInvariant();
        if (string.IsNullOrWhiteSpace(keyword))
        {
            return ServiceResult<KeywordRuleDto>.Fail(400, "Keyword is required.");
        }

        var entity = await dbContext.KeywordRules
            .FirstOrDefaultAsync(k => k.Id == id && k.UserId == userId && !k.IsDeleted, cancellationToken);

        if (entity is null)
        {
            return ServiceResult<KeywordRuleDto>.Fail(404, "Keyword rule not found.");
        }

        var categoryValid = await dbContext.Categories.AnyAsync(
            c => c.Id == request.CategoryId && !c.IsDeleted && (c.UserId == null || c.UserId == userId),
            cancellationToken);

        if (!categoryValid)
        {
            return ServiceResult<KeywordRuleDto>.Fail(400, "Category not found.");
        }

        var duplicateActive = await dbContext.KeywordRules.AnyAsync(
            k => k.Id != id
                && k.UserId == userId
                && k.Keyword == keyword
                && k.Type == request.Type
                && !k.IsDeleted,
            cancellationToken);

        if (duplicateActive)
        {
            return ServiceResult<KeywordRuleDto>.Fail(
                409,
                "Another active keyword rule already exists for this keyword and transaction type.");
        }

        entity.Keyword = keyword;
        entity.CategoryId = request.CategoryId;
        entity.Type = request.Type;
        entity.UsageCount = Math.Max(1, request.UsageCount);
        entity.UpdatedAt = UtcClock.NowMillis();

        await dbContext.SaveChangesAsync(cancellationToken);

        return ServiceResult<KeywordRuleDto>.Ok(entity.ToDto());
    }

    public async Task<ServiceResult> DeleteAsync(
        string userId,
        Guid id,
        CancellationToken cancellationToken = default)
    {
        var entity = await dbContext.KeywordRules
            .FirstOrDefaultAsync(k => k.Id == id && k.UserId == userId && !k.IsDeleted, cancellationToken);

        if (entity is null)
        {
            return ServiceResult.Fail(404, "Keyword rule not found.");
        }

        entity.IsDeleted = true;
        entity.UpdatedAt = UtcClock.NowMillis();
        await dbContext.SaveChangesAsync(cancellationToken);

        return ServiceResult.NoContent();
    }
}
