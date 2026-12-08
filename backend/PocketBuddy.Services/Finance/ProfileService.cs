using System.ComponentModel.DataAnnotations;
using Microsoft.AspNetCore.Identity;
using PocketBuddy.Repository.Identity;
using PocketBuddy.Services.Auth;
using PocketBuddy.Services.Common;

namespace PocketBuddy.Services.Finance;

public sealed record UpdateProfileRequest(
    [MaxLength(100)] string? DisplayName,
    [Required, MaxLength(10)] string BaseCurrency,
    [Range(1, 28)] int CycleStartDay);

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

public sealed class ProfileService(UserManager<ApplicationUser> userManager) : IProfileService
{
    public async Task<ServiceResult<UserProfileDto>> GetAsync(
        string userId,
        CancellationToken cancellationToken = default)
    {
        var user = await userManager.FindByIdAsync(userId);
        return user is null
            ? ServiceResult<UserProfileDto>.Fail(404, "User not found.")
            : ServiceResult<UserProfileDto>.Ok(user.ToProfileDto());
    }

    public async Task<ServiceResult<UserProfileDto>> UpdateAsync(
        string userId,
        UpdateProfileRequest request,
        CancellationToken cancellationToken = default)
    {
        var user = await userManager.FindByIdAsync(userId);
        if (user is null)
        {
            return ServiceResult<UserProfileDto>.Fail(404, "User not found.");
        }

        var currency = request.BaseCurrency.Trim().ToUpperInvariant();
        if (string.IsNullOrWhiteSpace(currency))
        {
            return ServiceResult<UserProfileDto>.Fail(400, "Base currency is required.");
        }

        user.DisplayName = request.DisplayName?.Trim() ?? string.Empty;
        user.BaseCurrency = currency;
        user.CycleStartDay = Math.Clamp(request.CycleStartDay, 1, 28);

        var updateResult = await userManager.UpdateAsync(user);
        if (!updateResult.Succeeded)
        {
            var errors = string.Join(" ", updateResult.Errors.Select(e => e.Description));
            return ServiceResult<UserProfileDto>.Fail(400, errors);
        }

        return ServiceResult<UserProfileDto>.Ok(user.ToProfileDto());
    }
}
