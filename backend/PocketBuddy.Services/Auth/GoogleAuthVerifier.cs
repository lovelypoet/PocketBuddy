using System.IdentityModel.Tokens.Jwt;
using System.Security.Claims;
using Microsoft.Extensions.Logging;
using Microsoft.Extensions.Options;
using Microsoft.IdentityModel.Tokens;

namespace PocketBuddy.Services.Auth;

public sealed class GoogleAuthVerifier(
    IHttpClientFactory httpClientFactory,
    IOptions<ExternalAuthOptions> options,
    ILogger<GoogleAuthVerifier> logger) : IExternalAuthVerifier
{
    private const string GoogleCertsUrl = "https://www.googleapis.com/oauth2/v3/certs";
    private static readonly string[] ValidIssuers = ["https://accounts.google.com", "accounts.google.com"];
    private static readonly TimeSpan JwksCacheDuration = TimeSpan.FromHours(1);

    private static readonly SemaphoreSlim JwksLock = new(1, 1);
    private static JsonWebKeySet? _cachedJwks;
    private static DateTimeOffset _jwksExpiresAt = DateTimeOffset.MinValue;

    public string Provider => ExternalAuthProviders.Google;

    public async Task<ExternalUserInfo?> VerifyAsync(string token, CancellationToken cancellationToken = default)
    {
        var clientIds = options.Value.Google.ClientIds
            .Where(id => !string.IsNullOrWhiteSpace(id))
            .ToArray();

        if (clientIds.Length == 0)
        {
            throw new InvalidOperationException("ExternalAuth:Google:ClientIds must be configured for Google login.");
        }

        try
        {
            var jwks = await GetGoogleJwksAsync(cancellationToken);
            var handler = new JwtSecurityTokenHandler { MapInboundClaims = false };

            var validationParameters = new TokenValidationParameters
            {
                ValidateIssuer = true,
                ValidIssuers = ValidIssuers,
                ValidateAudience = true,
                ValidAudiences = clientIds,
                ValidateLifetime = true,
                ClockSkew = TimeSpan.FromMinutes(1),
                ValidateIssuerSigningKey = true,
                IssuerSigningKeys = jwks.GetSigningKeys()
            };

            var principal = handler.ValidateToken(token, validationParameters, out _);

            var sub = principal.FindFirstValue(JwtRegisteredClaimNames.Sub);
            if (string.IsNullOrWhiteSpace(sub))
            {
                return null;
            }

            var email = principal.FindFirstValue(JwtRegisteredClaimNames.Email);
            var emailVerifiedRaw = principal.FindFirstValue("email_verified");
            var emailVerified = string.Equals(emailVerifiedRaw, "true", StringComparison.OrdinalIgnoreCase);
            var displayName = principal.FindFirstValue("name");

            return new ExternalUserInfo(
                Provider: ExternalAuthProviders.Google,
                ProviderDisplayName: "Google",
                ProviderUserId: sub,
                Email: email,
                EmailVerified: emailVerified,
                DisplayName: displayName);
        }
        catch (SecurityTokenException ex)
        {
            logger.LogWarning(ex, "Google ID token validation failed.");
            return null;
        }
        catch (Exception ex) when (ex is ArgumentException or HttpRequestException)
        {
            logger.LogWarning(ex, "Unable to verify Google ID token.");
            return null;
        }
    }

    private async Task<JsonWebKeySet> GetGoogleJwksAsync(CancellationToken cancellationToken)
    {
        if (_cachedJwks is not null && DateTimeOffset.UtcNow < _jwksExpiresAt)
        {
            return _cachedJwks;
        }

        await JwksLock.WaitAsync(cancellationToken);
        try
        {
            if (_cachedJwks is not null && DateTimeOffset.UtcNow < _jwksExpiresAt)
            {
                return _cachedJwks;
            }

            var client = httpClientFactory.CreateClient(nameof(GoogleAuthVerifier));
            var json = await client.GetStringAsync(GoogleCertsUrl, cancellationToken);
            _cachedJwks = new JsonWebKeySet(json);
            _jwksExpiresAt = DateTimeOffset.UtcNow.Add(JwksCacheDuration);
            return _cachedJwks;
        }
        finally
        {
            JwksLock.Release();
        }
    }
}
