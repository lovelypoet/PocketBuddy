using System.Net.Http.Json;
using System.Text.Json.Serialization;
using Microsoft.Extensions.Logging;
using Microsoft.Extensions.Options;

namespace PocketBuddy.Services.Auth;

public sealed class FacebookAuthVerifier(
    IHttpClientFactory httpClientFactory,
    IOptions<ExternalAuthOptions> options,
    ILogger<FacebookAuthVerifier> logger) : IExternalAuthVerifier
{
    public string Provider => ExternalAuthProviders.Facebook;

    public async Task<ExternalUserInfo?> VerifyAsync(string token, CancellationToken cancellationToken = default)
    {
        var fb = options.Value.Facebook;
        if (string.IsNullOrWhiteSpace(fb.AppId) || string.IsNullOrWhiteSpace(fb.AppSecret))
        {
            throw new InvalidOperationException(
                "ExternalAuth:Facebook:AppId and ExternalAuth:Facebook:AppSecret must be configured for Facebook login.");
        }

        try
        {
            var client = httpClientFactory.CreateClient(nameof(FacebookAuthVerifier));
            var appAccessToken = $"{fb.AppId}|{fb.AppSecret}";

            var debugUrl =
                $"https://graph.facebook.com/debug_token?input_token={Uri.EscapeDataString(token)}&access_token={Uri.EscapeDataString(appAccessToken)}";

            var debugResponse = await client.GetFromJsonAsync<FacebookDebugTokenEnvelope>(debugUrl, cancellationToken);
            var debugData = debugResponse?.Data;

            if (debugData is null
                || !debugData.IsValid
                || !string.Equals(debugData.AppId, fb.AppId, StringComparison.Ordinal)
                || string.IsNullOrWhiteSpace(debugData.UserId))
            {
                logger.LogWarning("Facebook access token failed debug_token validation.");
                return null;
            }

            var meUrl =
                $"https://graph.facebook.com/me?fields=id,name,email&access_token={Uri.EscapeDataString(token)}";

            var me = await client.GetFromJsonAsync<FacebookMeResponse>(meUrl, cancellationToken);
            if (me is null || !string.Equals(me.Id, debugData.UserId, StringComparison.Ordinal))
            {
                logger.LogWarning("Facebook profile response did not match debug_token user ID.");
                return null;
            }

            return new ExternalUserInfo(
                Provider: ExternalAuthProviders.Facebook,
                ProviderDisplayName: "Facebook",
                ProviderUserId: me.Id,
                Email: me.Email,
                EmailVerified: !string.IsNullOrWhiteSpace(me.Email),
                DisplayName: me.Name);
        }
        catch (HttpRequestException ex)
        {
            logger.LogWarning(ex, "Facebook Graph API request failed.");
            return null;
        }
    }

    private sealed class FacebookDebugTokenEnvelope
    {
        [JsonPropertyName("data")]
        public FacebookDebugTokenData? Data { get; set; }
    }

    private sealed class FacebookDebugTokenData
    {
        [JsonPropertyName("app_id")]
        public string? AppId { get; set; }

        [JsonPropertyName("is_valid")]
        public bool IsValid { get; set; }

        [JsonPropertyName("user_id")]
        public string? UserId { get; set; }
    }

    private sealed class FacebookMeResponse
    {
        [JsonPropertyName("id")]
        public string Id { get; set; } = string.Empty;

        [JsonPropertyName("name")]
        public string? Name { get; set; }

        [JsonPropertyName("email")]
        public string? Email { get; set; }
    }
}
