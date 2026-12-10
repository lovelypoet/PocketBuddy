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
        var appId = options.Value.Facebook.AppId?.Trim();
        var appSecret = options.Value.Facebook.AppSecret?.Trim();

        if (string.IsNullOrWhiteSpace(appId) || string.IsNullOrWhiteSpace(appSecret))
        {
            throw new InvalidOperationException(
                "ExternalAuth:Facebook:AppId and ExternalAuth:Facebook:AppSecret must be configured for Facebook login.");
        }

        try
        {
            var client = httpClientFactory.CreateClient(nameof(FacebookAuthVerifier));
            var appAccessToken = $"{appId}|{appSecret}";

            var debugUrl =
                $"https://graph.facebook.com/v21.0/debug_token?input_token={Uri.EscapeDataString(token)}&access_token={Uri.EscapeDataString(appAccessToken)}";

            using var debugHttpResponse = await client.GetAsync(debugUrl, cancellationToken);
            if (!debugHttpResponse.IsSuccessStatusCode)
            {
                var errorBody = await debugHttpResponse.Content.ReadAsStringAsync(cancellationToken);
                logger.LogWarning(
                    "Facebook debug_token failed with HTTP {StatusCode} for AppId {AppId}. Response: {ErrorBody}",
                    (int)debugHttpResponse.StatusCode,
                    appId,
                    errorBody);
                return null;
            }

            var debugResponse = await debugHttpResponse.Content.ReadFromJsonAsync<FacebookDebugTokenEnvelope>(cancellationToken);
            var debugData = debugResponse?.Data;

            if (debugData is null
                || !debugData.IsValid
                || !string.Equals(debugData.AppId, appId, StringComparison.Ordinal)
                || string.IsNullOrWhiteSpace(debugData.UserId))
            {
                logger.LogWarning(
                    "Facebook access token failed validation. IsValid={IsValid}, ExpectedAppId={ExpectedAppId}, TokenAppId={TokenAppId}, HasUserId={HasUserId}",
                    debugData?.IsValid,
                    appId,
                    debugData?.AppId,
                    !string.IsNullOrWhiteSpace(debugData?.UserId));
                return null;
            }

            var meUrl =
                $"https://graph.facebook.com/v21.0/me?fields=id,name,email&access_token={Uri.EscapeDataString(token)}";

            using var meHttpResponse = await client.GetAsync(meUrl, cancellationToken);
            if (!meHttpResponse.IsSuccessStatusCode)
            {
                var errorBody = await meHttpResponse.Content.ReadAsStringAsync(cancellationToken);
                logger.LogWarning(
                    "Facebook /me failed with HTTP {StatusCode}. Response: {ErrorBody}",
                    (int)meHttpResponse.StatusCode,
                    errorBody);
                return null;
            }

            var me = await meHttpResponse.Content.ReadFromJsonAsync<FacebookMeResponse>(cancellationToken);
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
