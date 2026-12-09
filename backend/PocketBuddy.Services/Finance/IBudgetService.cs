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
