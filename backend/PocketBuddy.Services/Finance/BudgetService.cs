using Microsoft.EntityFrameworkCore;
using PocketBuddy.Domain.Entities;
using PocketBuddy.Repository.Persistence;
using PocketBuddy.Services.Common;

namespace PocketBuddy.Services.Finance;

public interface IBudgetService
{
    Task<IReadOnlyList<BudgetDto>> GetAllAsync(
        string userId,
        string? yearMonth = null,
        bool includeDeleted = false,
        CancellationToken cancellationToken = default);

    Task<ServiceResult<BudgetDto>> GetByIdAsync(
        string userId,
        Guid id,
        bool includeDeleted = false,
        CancellationToken cancellationToken = default);

    Task<ServiceResult<BudgetDto>> CreateAsync(
        string userId,
        CreateBudgetRequest request,
        CancellationToken cancellationToken = default);

    Task<ServiceResult<BudgetDto>> UpdateAsync(
        string userId,
        Guid id,
        UpdateBudgetRequest request,
        CancellationToken cancellationToken = default);

    Task<ServiceResult> DeleteAsync(
        string userId,
        Guid id,
        CancellationToken cancellationToken = default);
}

public sealed class BudgetService(ApplicationDbContext dbContext) : IBudgetService
{
    public async Task<IReadOnlyList<BudgetDto>> GetAllAsync(
        string userId,
        string? yearMonth = null,
        bool includeDeleted = false,
        CancellationToken cancellationToken = default)
    {
        var query = dbContext.Budgets
            .AsNoTracking()
            .Where(b => b.UserId == userId);

        if (!includeDeleted)
        {
            query = query.Where(b => !b.IsDeleted);
        }

        if (!string.IsNullOrWhiteSpace(yearMonth))
        {
            var normalized = yearMonth.Trim();
            query = query.Where(b => b.YearMonth == normalized);
        }

        var budgets = await query
            .OrderByDescending(b => b.YearMonth)
            .ThenBy(b => b.CategoryId)
            .ToListAsync(cancellationToken);

        return budgets.Select(b => b.ToDto()).ToList();
    }

    public async Task<ServiceResult<BudgetDto>> GetByIdAsync(
        string userId,
        Guid id,
        bool includeDeleted = false,
        CancellationToken cancellationToken = default)
    {
        var budget = await dbContext.Budgets
            .AsNoTracking()
            .FirstOrDefaultAsync(
                b => b.Id == id && b.UserId == userId && (includeDeleted || !b.IsDeleted),
                cancellationToken);

        return budget is null
            ? ServiceResult<BudgetDto>.Fail(404, "Budget not found.")
            : ServiceResult<BudgetDto>.Ok(budget.ToDto());
    }

    public async Task<ServiceResult<BudgetDto>> CreateAsync(
        string userId,
        CreateBudgetRequest request,
        CancellationToken cancellationToken = default)
    {
        if (request.Id == Guid.Empty)
        {
            return ServiceResult<BudgetDto>.Fail(400, "Budget ID cannot be empty.");
        }

        var categoryValid = await dbContext.Categories.AnyAsync(
            c => c.Id == request.CategoryId && !c.IsDeleted && (c.UserId == null || c.UserId == userId),
            cancellationToken);

        if (!categoryValid)
        {
            return ServiceResult<BudgetDto>.Fail(400, "Category not found.");
        }

        var yearMonth = request.YearMonth.Trim();
        var id = request.Id ?? Guid.NewGuid();

        if (await dbContext.Budgets.AnyAsync(b => b.Id == id, cancellationToken))
        {
            return ServiceResult<BudgetDto>.Fail(409, "A budget with this ID already exists.");
        }

        var duplicateActive = await dbContext.Budgets.AnyAsync(
            b => b.UserId == userId
                && b.CategoryId == request.CategoryId
                && b.YearMonth == yearMonth
                && !b.IsDeleted,
            cancellationToken);

        if (duplicateActive)
        {
            return ServiceResult<BudgetDto>.Fail(
                409,
                "An active budget already exists for this category and month.");
        }

        var entity = new Budget
        {
            Id = id,
            UserId = userId,
            CategoryId = request.CategoryId,
            YearMonth = yearMonth,
            LimitAmount = request.LimitAmount,
            UpdatedAt = UtcClock.NowMillis(),
            IsDeleted = false
        };

        dbContext.Budgets.Add(entity);
        await dbContext.SaveChangesAsync(cancellationToken);

        return ServiceResult<BudgetDto>.Ok(entity.ToDto(), 201);
    }

    public async Task<ServiceResult<BudgetDto>> UpdateAsync(
        string userId,
        Guid id,
        UpdateBudgetRequest request,
        CancellationToken cancellationToken = default)
    {
        var entity = await dbContext.Budgets
            .FirstOrDefaultAsync(b => b.Id == id && b.UserId == userId && !b.IsDeleted, cancellationToken);

        if (entity is null)
        {
            return ServiceResult<BudgetDto>.Fail(404, "Budget not found.");
        }

        entity.LimitAmount = request.LimitAmount;
        entity.UpdatedAt = UtcClock.NowMillis();

        await dbContext.SaveChangesAsync(cancellationToken);

        return ServiceResult<BudgetDto>.Ok(entity.ToDto());
    }

    public async Task<ServiceResult> DeleteAsync(
        string userId,
        Guid id,
        CancellationToken cancellationToken = default)
    {
        var entity = await dbContext.Budgets
            .FirstOrDefaultAsync(b => b.Id == id && b.UserId == userId && !b.IsDeleted, cancellationToken);

        if (entity is null)
        {
            return ServiceResult.Fail(404, "Budget not found.");
        }

        entity.IsDeleted = true;
        entity.UpdatedAt = UtcClock.NowMillis();
        await dbContext.SaveChangesAsync(cancellationToken);

        return ServiceResult.NoContent();
    }
}
