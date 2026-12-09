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
