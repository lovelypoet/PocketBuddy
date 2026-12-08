using System.ComponentModel.DataAnnotations;
using PocketBuddy.Repository.Identity;

namespace PocketBuddy.Services.Auth;

public sealed record RegisterRequest(
    [Required, EmailAddress, MaxLength(256)] string Email,
    [Required, MinLength(8), MaxLength(128)] string Password,
    [MaxLength(100)] string? DisplayName = null,
    [MaxLength(10)] string BaseCurrency = "VND",
    [Range(1, 28)] int CycleStartDay = 1,
    [MaxLength(200)] string? DeviceName = null);

public sealed record LoginRequest(
    [Required, EmailAddress, MaxLength(256)] string Email,
    [Required, MaxLength(128)] string Password,
    [MaxLength(200)] string? DeviceName = null);

public sealed record RefreshTokenRequest(
    [Required] string RefreshToken,
    [MaxLength(200)] string? DeviceName = null);

public sealed record LogoutRequest(
    [Required] string RefreshToken);

public sealed record UserProfileDto(
    string Id,
    string Email,
    string DisplayName,
    string BaseCurrency,
    int CycleStartDay);

public sealed record AuthResponse(
    string AccessToken,
    string RefreshToken,
    long AccessTokenExpiresAtMillis,
    long RefreshTokenExpiresAtMillis,
    UserProfileDto User);

public sealed record AuthResult<T>(
    bool Succeeded,
    int StatusCode,
    string? Error,
    T? Data)
{
    public static AuthResult<T> Ok(T data, int statusCode = 200) => new(true, statusCode, null, data);
    public static AuthResult<T> Fail(int statusCode, string error) => new(false, statusCode, error, default);
}

public static class UserProfileMappings
{
    public static UserProfileDto ToProfileDto(this ApplicationUser user) => new(
        user.Id,
        user.Email ?? string.Empty,
        user.DisplayName,
        user.BaseCurrency,
        user.CycleStartDay);
}
