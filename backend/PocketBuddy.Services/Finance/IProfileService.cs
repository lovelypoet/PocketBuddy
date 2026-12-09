using PocketBuddy.Services.Auth;
using PocketBuddy.Services.Common;

namespace PocketBuddy.Services.Finance;

public interface IProfileService
{
    Task<ServiceResult<UserProfileDto>> GetAsync(
        string userId,
        CancellationToken cancellationToken = default);

    Task<ServiceResult<UserProfileDto>> UpdateAsync(
        string userId,
        UpdateProfileRequest request,
        CancellationToken cancellationToken = default);
}
