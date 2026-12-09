using PocketBuddy.Domain.Enums;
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
