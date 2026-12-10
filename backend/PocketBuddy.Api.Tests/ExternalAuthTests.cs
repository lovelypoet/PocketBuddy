using System.Collections.Concurrent;
using System.Net;
using System.Net.Http.Json;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.DependencyInjection.Extensions;
using PocketBuddy.Repository.Persistence;
using PocketBuddy.Services.Auth;

namespace PocketBuddy.Api.Tests;

public sealed class ExternalAuthTests : IClassFixture<ExternalAuthTests.ExternalAuthWebApplicationFactory>
{
    private readonly ExternalAuthWebApplicationFactory _factory;
    private readonly HttpClient _client;

    public ExternalAuthTests(ExternalAuthWebApplicationFactory factory)
    {
        _factory = factory;
        _client = factory.CreateClient();
    }

    [Fact]
    public async Task GoogleLoginCreatesUserAndReusesExistingLoginOnSecondSignIn()
    {
        var token = $"google-token-{Guid.NewGuid():N}";
        var providerUserId = $"google-sub-{Guid.NewGuid():N}";
        var email = $"google_{Guid.NewGuid():N}@pocketbuddy.test";

        _factory.GoogleTokens[token] = new ExternalUserInfo(
            ExternalAuthProviders.Google,
            "Google",
            providerUserId,
            email,
            EmailVerified: true,
            DisplayName: "Google User");

        // First sign-in creates user + user_logins record
        var firstResponse = await _client.PostAsJsonAsync("/api/auth/google", new GoogleLoginRequest(token, "Android"));
        Assert.Equal(HttpStatusCode.OK, firstResponse.StatusCode);
        var firstAuth = await firstResponse.Content.ReadFromJsonAsync<AuthResponse>();
        Assert.NotNull(firstAuth);
        Assert.Equal(email, firstAuth.User.Email);
        Assert.Equal("Google User", firstAuth.User.DisplayName);

        // Verify user_logins row exists in PostgreSQL
        using (var scope = _factory.Services.CreateScope())
        {
            var db = scope.ServiceProvider.GetRequiredService<ApplicationDbContext>();
            var login = await db.UserLogins.FirstOrDefaultAsync(l =>
                l.LoginProvider == ExternalAuthProviders.Google && l.ProviderKey == providerUserId);
            Assert.NotNull(login);
            Assert.Equal(firstAuth.User.Id, login.UserId);
        }

        // Second sign-in logs into the exact same user
        var secondResponse = await _client.PostAsJsonAsync("/api/auth/google", new GoogleLoginRequest(token, "Web"));
        Assert.Equal(HttpStatusCode.OK, secondResponse.StatusCode);
        var secondAuth = await secondResponse.Content.ReadFromJsonAsync<AuthResponse>();
        Assert.NotNull(secondAuth);
        Assert.Equal(firstAuth.User.Id, secondAuth.User.Id);

        await CleanupUserAsync(firstAuth.User.Id);
    }

    [Fact]
    public async Task GoogleLoginAutoLinksToExistingEmailPasswordAccount()
    {
        var email = $"linked_{Guid.NewGuid():N}@pocketbuddy.test";
        const string password = "Password123";

        // Register with email + password first
        var registerResponse = await _client.PostAsJsonAsync("/api/auth/register", new RegisterRequest(
            Email: email,
            Password: password,
            DisplayName: "Original User"));
        Assert.Equal(HttpStatusCode.Created, registerResponse.StatusCode);
        var registered = await registerResponse.Content.ReadFromJsonAsync<AuthResponse>();
        Assert.NotNull(registered);

        // Sign in with Google using the same verified email
        var googleToken = $"google-link-{Guid.NewGuid():N}";
        var providerUserId = $"google-sub-{Guid.NewGuid():N}";
        _factory.GoogleTokens[googleToken] = new ExternalUserInfo(
            ExternalAuthProviders.Google,
            "Google",
            providerUserId,
            email,
            EmailVerified: true,
            DisplayName: "Google Name");

        var googleResponse = await _client.PostAsJsonAsync("/api/auth/google", new GoogleLoginRequest(googleToken));
        Assert.Equal(HttpStatusCode.OK, googleResponse.StatusCode);
        var googleAuth = await googleResponse.Content.ReadFromJsonAsync<AuthResponse>();
        Assert.NotNull(googleAuth);
        Assert.Equal(registered.User.Id, googleAuth.User.Id);

        // Password login still works
        var passwordLogin = await _client.PostAsJsonAsync("/api/auth/login", new LoginRequest(email, password));
        Assert.Equal(HttpStatusCode.OK, passwordLogin.StatusCode);

        await CleanupUserAsync(registered.User.Id);
    }

    [Fact]
    public async Task GoogleLoginRejectsInvalidTokenAndUnverifiedEmail()
    {
        // Unknown token -> 401
        var invalidResponse = await _client.PostAsJsonAsync("/api/auth/google", new GoogleLoginRequest("invalid-token"));
        Assert.Equal(HttpStatusCode.Unauthorized, invalidResponse.StatusCode);

        // Unverified email -> 400
        var unverifiedToken = $"google-unverified-{Guid.NewGuid():N}";
        _factory.GoogleTokens[unverifiedToken] = new ExternalUserInfo(
            ExternalAuthProviders.Google,
            "Google",
            $"sub-{Guid.NewGuid():N}",
            $"unverified_{Guid.NewGuid():N}@pocketbuddy.test",
            EmailVerified: false,
            DisplayName: "Unverified");

        var unverifiedResponse = await _client.PostAsJsonAsync("/api/auth/google", new GoogleLoginRequest(unverifiedToken));
        Assert.Equal(HttpStatusCode.BadRequest, unverifiedResponse.StatusCode);
    }

    [Fact]
    public async Task FacebookLoginSucceedsWithEmailAndWithoutEmail()
    {
        // Phone-only Facebook user (no email) -> 200 OK with placeholder email and reused on repeat sign-in
        var noEmailToken = $"fb-no-email-{Guid.NewGuid():N}";
        var noEmailFbId = $"fb-id-{Guid.NewGuid():N}";
        _factory.FacebookTokens[noEmailToken] = new ExternalUserInfo(
            ExternalAuthProviders.Facebook,
            "Facebook",
            noEmailFbId,
            Email: null,
            EmailVerified: false,
            DisplayName: "Phone Only User");

        var noEmailResponse = await _client.PostAsJsonAsync("/api/auth/facebook", new FacebookLoginRequest(noEmailToken));
        Assert.Equal(HttpStatusCode.OK, noEmailResponse.StatusCode);
        var noEmailAuth = await noEmailResponse.Content.ReadFromJsonAsync<AuthResponse>();
        Assert.NotNull(noEmailAuth);
        Assert.Equal($"fb_{noEmailFbId}@facebook.pocketbuddy.local", noEmailAuth.User.Email);
        Assert.Equal("Phone Only User", noEmailAuth.User.DisplayName);

        // Repeat login for phone-only Facebook user returns the exact same user
        var repeatNoEmailResponse = await _client.PostAsJsonAsync("/api/auth/facebook", new FacebookLoginRequest(noEmailToken));
        Assert.Equal(HttpStatusCode.OK, repeatNoEmailResponse.StatusCode);
        var repeatNoEmailAuth = await repeatNoEmailResponse.Content.ReadFromJsonAsync<AuthResponse>();
        Assert.NotNull(repeatNoEmailAuth);
        Assert.Equal(noEmailAuth.User.Id, repeatNoEmailAuth.User.Id);

        await CleanupUserAsync(noEmailAuth.User.Id);

        // Valid Facebook token with email -> 200 OK
        var validToken = $"fb-valid-{Guid.NewGuid():N}";
        var fbUserId = $"fb-id-{Guid.NewGuid():N}";
        var email = $"fb_{Guid.NewGuid():N}@pocketbuddy.test";
        _factory.FacebookTokens[validToken] = new ExternalUserInfo(
            ExternalAuthProviders.Facebook,
            "Facebook",
            fbUserId,
            email,
            EmailVerified: true,
            DisplayName: "Facebook User");

        var okResponse = await _client.PostAsJsonAsync("/api/auth/facebook", new FacebookLoginRequest(validToken, "Android"));
        Assert.Equal(HttpStatusCode.OK, okResponse.StatusCode);
        var fbAuth = await okResponse.Content.ReadFromJsonAsync<AuthResponse>();
        Assert.NotNull(fbAuth);
        Assert.Equal(email, fbAuth.User.Email);

        using (var scope = _factory.Services.CreateScope())
        {
            var db = scope.ServiceProvider.GetRequiredService<ApplicationDbContext>();
            var login = await db.UserLogins.FirstOrDefaultAsync(l =>
                l.LoginProvider == ExternalAuthProviders.Facebook && l.ProviderKey == fbUserId);
            Assert.NotNull(login);
            Assert.Equal(fbAuth.User.Id, login.UserId);
        }

        await CleanupUserAsync(fbAuth.User.Id);
    }

    private async Task CleanupUserAsync(string userId)
    {
        using var scope = _factory.Services.CreateScope();
        var db = scope.ServiceProvider.GetRequiredService<ApplicationDbContext>();
        var user = await db.Users.FirstOrDefaultAsync(u => u.Id == userId);
        if (user is not null)
        {
            db.Users.Remove(user);
            await db.SaveChangesAsync();
        }
    }

    public sealed class ExternalAuthWebApplicationFactory : WebApplicationFactory<Program>
    {
        public ConcurrentDictionary<string, ExternalUserInfo> GoogleTokens { get; } = new();
        public ConcurrentDictionary<string, ExternalUserInfo> FacebookTokens { get; } = new();

        protected override void ConfigureWebHost(IWebHostBuilder builder)
        {
            var connectionString = Environment.GetEnvironmentVariable("ConnectionStrings__DefaultConnection")
                ?? "Host=127.0.0.1;Port=5433;Database=pocketbuddy;Username=pocketbuddy;Password=pocketbuddy_dev";

            builder.ConfigureAppConfiguration((_, config) =>
            {
                config.AddInMemoryCollection(new Dictionary<string, string?>
                {
                    ["ConnectionStrings:DefaultConnection"] = connectionString,
                    ["Jwt:Issuer"] = "PocketBuddy.Tests",
                    ["Jwt:Audience"] = "PocketBuddy.Clients",
                    ["Jwt:SigningKey"] = "PocketBuddy_Test_Signing_Key_At_Least_32_Chars_Long!",
                    ["Jwt:AccessTokenMinutes"] = "15",
                    ["Jwt:RefreshTokenDays"] = "7"
                });
            });

            builder.ConfigureServices(services =>
            {
                services.RemoveAll<IExternalAuthVerifier>();
                services.AddSingleton<IExternalAuthVerifier>(
                    new FakeExternalAuthVerifier(ExternalAuthProviders.Google, GoogleTokens));
                services.AddSingleton<IExternalAuthVerifier>(
                    new FakeExternalAuthVerifier(ExternalAuthProviders.Facebook, FacebookTokens));
            });
        }
    }

    private sealed class FakeExternalAuthVerifier(
        string provider,
        ConcurrentDictionary<string, ExternalUserInfo> tokens) : IExternalAuthVerifier
    {
        public string Provider => provider;

        public Task<ExternalUserInfo?> VerifyAsync(string token, CancellationToken cancellationToken = default)
        {
            tokens.TryGetValue(token, out var user);
            return Task.FromResult(user);
        }
    }
}
