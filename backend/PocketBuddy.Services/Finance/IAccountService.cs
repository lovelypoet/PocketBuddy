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
