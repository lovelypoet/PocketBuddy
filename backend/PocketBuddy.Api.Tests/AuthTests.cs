using System.Net;
using System.Net.Http.Headers;
using System.Net.Http.Json;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using PocketBuddy.Repository.Persistence;
using PocketBuddy.Services.Auth;

namespace PocketBuddy.Api.Tests;

public sealed class AuthTests : IClassFixture<AuthTests.AuthWebApplicationFactory>
{
    private readonly AuthWebApplicationFactory _factory;
    private readonly HttpClient _client;

    public AuthTests(AuthWebApplicationFactory factory)
    {
        _factory = factory;
        _client = factory.CreateClient();
    }

    [Fact]
    public async Task RegisterLoginMeAndLogoutFlowSucceeds()
    {
        var email = $"user_{Guid.NewGuid():N}@pocketbuddy.test";
        const string password = "Password123";

        // 1. Register
        var registerResponse = await _client.PostAsJsonAsync("/api/auth/register", new RegisterRequest(
            Email: email,
            Password: password,
            DisplayName: "Pocket Tester",
            BaseCurrency: "VND",
            CycleStartDay: 5,
            DeviceName: "Pixel 7"));

        Assert.Equal(HttpStatusCode.Created, registerResponse.StatusCode);
        var registerBody = await registerResponse.Content.ReadFromJsonAsync<AuthResponse>();
        Assert.NotNull(registerBody);
        Assert.False(string.IsNullOrWhiteSpace(registerBody.AccessToken));
        Assert.False(string.IsNullOrWhiteSpace(registerBody.RefreshToken));
        Assert.Equal("Pocket Tester", registerBody.User.DisplayName);
        Assert.Equal("VND", registerBody.User.BaseCurrency);
        Assert.Equal(5, registerBody.User.CycleStartDay);

        // 2. /me without token -> 401
        var unauthResponse = await _client.GetAsync("/api/auth/me");
        Assert.Equal(HttpStatusCode.Unauthorized, unauthResponse.StatusCode);

        // 3. /me with Bearer token -> 200
        using var meRequest = new HttpRequestMessage(HttpMethod.Get, "/api/auth/me");
        meRequest.Headers.Authorization = new AuthenticationHeaderValue("Bearer", registerBody.AccessToken);
        var meResponse = await _client.SendAsync(meRequest);
        Assert.Equal(HttpStatusCode.OK, meResponse.StatusCode);
        var profile = await meResponse.Content.ReadFromJsonAsync<UserProfileDto>();
        Assert.NotNull(profile);
        Assert.Equal(email, profile.Email);

        // 4. Login with wrong password -> 401
        var badLoginResponse = await _client.PostAsJsonAsync("/api/auth/login", new LoginRequest(email, "WrongPass123"));
        Assert.Equal(HttpStatusCode.Unauthorized, badLoginResponse.StatusCode);

        // 5. Login with valid password -> 200
        var loginResponse = await _client.PostAsJsonAsync("/api/auth/login", new LoginRequest(email, password, "Web"));
        Assert.Equal(HttpStatusCode.OK, loginResponse.StatusCode);
        var loginBody = await loginResponse.Content.ReadFromJsonAsync<AuthResponse>();
        Assert.NotNull(loginBody);

        // 6. Logout revokes refresh token
        using var logoutRequest = new HttpRequestMessage(HttpMethod.Post, "/api/auth/logout")
        {
            Content = JsonContent.Create(new LogoutRequest(loginBody.RefreshToken))
        };
        logoutRequest.Headers.Authorization = new AuthenticationHeaderValue("Bearer", loginBody.AccessToken);
        var logoutResponse = await _client.SendAsync(logoutRequest);
        Assert.Equal(HttpStatusCode.NoContent, logoutResponse.StatusCode);

        // 7. Using logged-out refresh token fails -> 401
        var afterLogoutRefresh = await _client.PostAsJsonAsync(
            "/api/auth/refresh",
            new RefreshTokenRequest(loginBody.RefreshToken));
        Assert.Equal(HttpStatusCode.Unauthorized, afterLogoutRefresh.StatusCode);

        await CleanupUserAsync(registerBody.User.Id);
    }

    [Fact]
    public async Task RefreshRotatesTokenAndDetectsReuseAcrossFamily()
    {
        var email = $"rotate_{Guid.NewGuid():N}@pocketbuddy.test";
        const string password = "Password123";

        var registerResponse = await _client.PostAsJsonAsync("/api/auth/register", new RegisterRequest(
            Email: email,
            Password: password,
            DisplayName: "Rotation Tester"));

        Assert.Equal(HttpStatusCode.Created, registerResponse.StatusCode);
        var initialAuth = await registerResponse.Content.ReadFromJsonAsync<AuthResponse>();
        Assert.NotNull(initialAuth);

        // Rotate token once: T1 -> T2 (same FamilyId)
        var refreshResponse = await _client.PostAsJsonAsync(
            "/api/auth/refresh",
            new RefreshTokenRequest(initialAuth.RefreshToken));
        Assert.Equal(HttpStatusCode.OK, refreshResponse.StatusCode);
        var rotatedAuth = await refreshResponse.Content.ReadFromJsonAsync<AuthResponse>();
        Assert.NotNull(rotatedAuth);
        Assert.NotEqual(initialAuth.RefreshToken, rotatedAuth.RefreshToken);

        // Verify DB records: T1 revoked with ReplacedByTokenId == T2.Id, same FamilyId
        using (var scope = _factory.Services.CreateScope())
        {
            var db = scope.ServiceProvider.GetRequiredService<ApplicationDbContext>();
            var tokens = await db.RefreshTokens
                .Where(rt => rt.UserId == initialAuth.User.Id)
                .OrderBy(rt => rt.CreatedAt)
                .ToListAsync();

            Assert.Equal(2, tokens.Count);
            Assert.Equal(tokens[0].FamilyId, tokens[1].FamilyId);
            Assert.NotNull(tokens[0].RevokedAt);
            Assert.Equal(tokens[1].Id, tokens[0].ReplacedByTokenId);
            Assert.Null(tokens[1].RevokedAt);
        }

        // Reuse attack: present T1 again -> 401 AND revokes T2 in the same family
        var reuseResponse = await _client.PostAsJsonAsync(
            "/api/auth/refresh",
            new RefreshTokenRequest(initialAuth.RefreshToken));
        Assert.Equal(HttpStatusCode.Unauthorized, reuseResponse.StatusCode);

        // Now even T2 must be rejected -> 401
        var t2AfterReuseResponse = await _client.PostAsJsonAsync(
            "/api/auth/refresh",
            new RefreshTokenRequest(rotatedAuth.RefreshToken));
        Assert.Equal(HttpStatusCode.Unauthorized, t2AfterReuseResponse.StatusCode);

        await CleanupUserAsync(initialAuth.User.Id);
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

    public sealed class AuthWebApplicationFactory : WebApplicationFactory<Program>
    {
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
        }
    }
}
