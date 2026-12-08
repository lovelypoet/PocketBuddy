using Microsoft.EntityFrameworkCore;
using PocketBuddy.Domain.Entities;
using PocketBuddy.Domain.Enums;
using PocketBuddy.Repository.Persistence;
using PocketBuddy.Services.Common;

namespace PocketBuddy.Services.Finance;

public interface ICategoryService
{
    Task<IReadOnlyList<CategoryDto>> GetAllAsync(
        string userId,
        CategoryType? type = null,
        bool includeDeleted = false,
        CancellationToken cancellationToken = default);

    Task<ServiceResult<CategoryDto>> GetByIdAsync(
        string userId,
        Guid id,
        bool includeDeleted = false,
        CancellationToken cancellationToken = default);

    Task<ServiceResult<CategoryDto>> CreateAsync(
        string userId,
        CreateCategoryRequest request,
        CancellationToken cancellationToken = default);

    Task<ServiceResult<CategoryDto>> UpdateAsync(
        string userId,
        Guid id,
        UpdateCategoryRequest request,
        CancellationToken cancellationToken = default);

    Task<ServiceResult> DeleteAsync(
        string userId,
        Guid id,
        CancellationToken cancellationToken = default);
}

public sealed class CategoryService(ApplicationDbContext dbContext) : ICategoryService
{
    public async Task<IReadOnlyList<CategoryDto>> GetAllAsync(
        string userId,
        CategoryType? type = null,
        bool includeDeleted = false,
        CancellationToken cancellationToken = default)
    {
        var query = dbContext.Categories
            .AsNoTracking()
            .Where(c => c.UserId == null || c.UserId == userId);

        if (!includeDeleted)
        {
            query = query.Where(c => !c.IsDeleted);
        }

        if (type.HasValue)
        {
            query = query.Where(c => c.Type == type.Value);
        }

        var categories = await query
            .OrderBy(c => c.SortOrder)
            .ThenBy(c => c.Name)
            .ToListAsync(cancellationToken);

        return categories.Select(c => c.ToDto()).ToList();
    }

    public async Task<ServiceResult<CategoryDto>> GetByIdAsync(
        string userId,
        Guid id,
        bool includeDeleted = false,
        CancellationToken cancellationToken = default)
    {
        var category = await dbContext.Categories
            .AsNoTracking()
            .FirstOrDefaultAsync(
                c => c.Id == id && (c.UserId == null || c.UserId == userId) && (includeDeleted || !c.IsDeleted),
                cancellationToken);

        return category is null
            ? ServiceResult<CategoryDto>.Fail(404, "Category not found.")
            : ServiceResult<CategoryDto>.Ok(category.ToDto());
    }

    public async Task<ServiceResult<CategoryDto>> CreateAsync(
        string userId,
        CreateCategoryRequest request,
        CancellationToken cancellationToken = default)
    {
        if (request.Id == Guid.Empty)
        {
            return ServiceResult<CategoryDto>.Fail(400, "Category ID cannot be empty.");
        }

        var name = request.Name.Trim();
        if (string.IsNullOrWhiteSpace(name))
        {
            return ServiceResult<CategoryDto>.Fail(400, "Category name is required.");
        }

        var id = request.Id ?? Guid.NewGuid();
        var exists = await dbContext.Categories.AnyAsync(c => c.Id == id, cancellationToken);
        if (exists)
        {
            return ServiceResult<CategoryDto>.Fail(409, "A category with this ID already exists.");
        }

        var entity = new Category
        {
            Id = id,
            UserId = userId,
            Name = name,
            Type = request.Type,
            IconKey = string.IsNullOrWhiteSpace(request.IconKey) ? "category" : request.IconKey.Trim(),
            ColorHex = request.ColorHex,
            IsDefault = request.IsDefault,
            SortOrder = request.SortOrder,
            UpdatedAt = UtcClock.NowMillis(),
            IsDeleted = false
        };

        dbContext.Categories.Add(entity);
        await dbContext.SaveChangesAsync(cancellationToken);

        return ServiceResult<CategoryDto>.Ok(entity.ToDto(), 201);
    }

    public async Task<ServiceResult<CategoryDto>> UpdateAsync(
        string userId,
        Guid id,
        UpdateCategoryRequest request,
        CancellationToken cancellationToken = default)
    {
        var name = request.Name.Trim();
        if (string.IsNullOrWhiteSpace(name))
        {
            return ServiceResult<CategoryDto>.Fail(400, "Category name is required.");
        }

        var entity = await dbContext.Categories
            .FirstOrDefaultAsync(
                c => c.Id == id && (c.UserId == null || c.UserId == userId) && !c.IsDeleted,
                cancellationToken);

        if (entity is null)
        {
            return ServiceResult<CategoryDto>.Fail(404, "Category not found.");
        }

        if (entity.UserId is null)
        {
            return ServiceResult<CategoryDto>.Fail(403, "Shared system categories cannot be modified.");
        }

        entity.Name = name;
        entity.Type = request.Type;
        entity.IconKey = string.IsNullOrWhiteSpace(request.IconKey) ? "category" : request.IconKey.Trim();
        entity.ColorHex = request.ColorHex;
        entity.IsDefault = request.IsDefault;
        entity.SortOrder = request.SortOrder;
        entity.UpdatedAt = UtcClock.NowMillis();

        await dbContext.SaveChangesAsync(cancellationToken);

        return ServiceResult<CategoryDto>.Ok(entity.ToDto());
    }

    public async Task<ServiceResult> DeleteAsync(
        string userId,
        Guid id,
        CancellationToken cancellationToken = default)
    {
        var entity = await dbContext.Categories
            .FirstOrDefaultAsync(
                c => c.Id == id && (c.UserId == null || c.UserId == userId) && !c.IsDeleted,
                cancellationToken);

        if (entity is null)
        {
            return ServiceResult.Fail(404, "Category not found.");
        }

        if (entity.UserId is null)
        {
            return ServiceResult.Fail(403, "Shared system categories cannot be deleted.");
        }

        entity.IsDeleted = true;
        entity.UpdatedAt = UtcClock.NowMillis();
        await dbContext.SaveChangesAsync(cancellationToken);

        return ServiceResult.NoContent();
    }
}
