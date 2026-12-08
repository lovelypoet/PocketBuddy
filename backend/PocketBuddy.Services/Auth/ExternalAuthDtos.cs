using System.ComponentModel.DataAnnotations;

namespace PocketBuddy.Services.Auth;

public static class ExternalAuthProviders
{
    public const string Google = "GOOGLE";
    public const string Facebook = "FACEBOOK";
}

public sealed record GoogleLoginRequest(
    [Required] string IdToken,
    [MaxLength(200)] string? DeviceName = null);

public sealed record FacebookLoginRequest(
    [Required] string AccessToken,
    [MaxLength(200)] string? DeviceName = null);

public sealed record ExternalUserInfo(
    string Provider,
    string ProviderDisplayName,
    string ProviderUserId,
    string? Email,
    bool EmailVerified,
    string? DisplayName);
