using PocketBuddy.Services.Common;

namespace PocketBuddy.Services.Finance;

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
