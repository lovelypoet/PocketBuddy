using Microsoft.AspNetCore.Identity;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Options;
using PocketBuddy.Domain.Entities;
using PocketBuddy.Repository.Identity;
using PocketBuddy.Repository.Persistence;

namespace PocketBuddy.Services.Auth;

public sealed class AuthService(
    UserManager<ApplicationUser> userManager,
    ApplicationDbContext dbContext,
    IJwtTokenService jwtTokenService,
    IEnumerable<IExternalAuthVerifier> externalAuthVerifiers,
    IOptions<JwtOptions> jwtOptions) : IAuthService
{
    private readonly JwtOptions _jwtOptions = jwtOptions.Value;

    public async Task<AuthResult<AuthResponse>> RegisterAsync(
        RegisterRequest request,
        CancellationToken cancellationToken = default)
    {
        var email = request.Email.Trim();
        var existingUser = await userManager.FindByEmailAsync(email);
        if (existingUser is not null)
        {
            return AuthResult<AuthResponse>.Fail(409, "An account with this email already exists.");
        }

        var baseCurrency = string.IsNullOrWhiteSpace(request.BaseCurrency)
            ? "VND"
            : request.BaseCurrency.Trim().ToUpperInvariant();

        var user = new ApplicationUser
        {
            UserName = email,
            Email = email,
            DisplayName = request.DisplayName?.Trim() ?? string.Empty,
            BaseCurrency = baseCurrency,
            CycleStartDay = Math.Clamp(request.CycleStartDay, 1, 28)
        };

        var createResult = await userManager.CreateAsync(user, request.Password);
        if (!createResult.Succeeded)
        {
            var errors = string.Join(" ", createResult.Errors.Select(e => e.Description));
            return AuthResult<AuthResponse>.Fail(400, errors);
        }

        var response = await IssueTokenPairAsync(user, Guid.NewGuid(), request.DeviceName, cancellationToken);
        return AuthResult<AuthResponse>.Ok(response, 201);
    }

    public async Task<AuthResult<AuthResponse>> LoginAsync(
        LoginRequest request,
        CancellationToken cancellationToken = default)
    {
        var email = request.Email.Trim();
        var user = await userManager.FindByEmailAsync(email);
        if (user is null)
        {
            return AuthResult<AuthResponse>.Fail(401, "Invalid email or password.");
        }

        if (await userManager.IsLockedOutAsync(user))
        {
            return AuthResult<AuthResponse>.Fail(423, "Account is temporarily locked. Please try again later.");
        }

        var validPassword = await userManager.CheckPasswordAsync(user, request.Password);
        if (!validPassword)
        {
            await userManager.AccessFailedAsync(user);
            return AuthResult<AuthResponse>.Fail(401, "Invalid email or password.");
        }

        await userManager.ResetAccessFailedCountAsync(user);

        var response = await IssueTokenPairAsync(user, Guid.NewGuid(), request.DeviceName, cancellationToken);
        return AuthResult<AuthResponse>.Ok(response);
    }

    public Task<AuthResult<AuthResponse>> LoginWithGoogleAsync(
        GoogleLoginRequest request,
        CancellationToken cancellationToken = default) =>
        ExternalLoginAsync(ExternalAuthProviders.Google, request.IdToken, request.DeviceName, cancellationToken);

    public Task<AuthResult<AuthResponse>> LoginWithFacebookAsync(
        FacebookLoginRequest request,
        CancellationToken cancellationToken = default) =>
        ExternalLoginAsync(ExternalAuthProviders.Facebook, request.AccessToken, request.DeviceName, cancellationToken);

    private async Task<AuthResult<AuthResponse>> ExternalLoginAsync(
        string provider,
        string token,
        string? deviceName,
        CancellationToken cancellationToken)
    {
        var verifier = externalAuthVerifiers.FirstOrDefault(v =>
            string.Equals(v.Provider, provider, StringComparison.OrdinalIgnoreCase));

        if (verifier is null)
        {
            return AuthResult<AuthResponse>.Fail(400, $"External login provider '{provider}' is not supported.");
        }

        var externalUser = await verifier.VerifyAsync(token, cancellationToken);
        if (externalUser is null)
        {
            return AuthResult<AuthResponse>.Fail(401, "Invalid or expired external authentication token.");
        }

        // 1. Check if this external login is already linked to a user (works even if email is absent).
        var user = await userManager.FindByLoginAsync(externalUser.Provider, externalUser.ProviderUserId);
        if (user is not null)
        {
            if (await userManager.IsLockedOutAsync(user))
            {
                return AuthResult<AuthResponse>.Fail(423, "Account is temporarily locked. Please try again later.");
            }

            var existingResponse = await IssueTokenPairAsync(user, Guid.NewGuid(), deviceName, cancellationToken);
            return AuthResult<AuthResponse>.Ok(existingResponse);
        }

        var loginInfo = new UserLoginInfo(
            externalUser.Provider,
            externalUser.ProviderUserId,
            externalUser.ProviderDisplayName);

        var hasEmail = !string.IsNullOrWhiteSpace(externalUser.Email);

        if (!hasEmail)
        {
            // Allow phone-only Facebook accounts (no email returned by Meta) via a non-linkable placeholder email.
            if (!string.Equals(externalUser.Provider, ExternalAuthProviders.Facebook, StringComparison.OrdinalIgnoreCase))
            {
                return AuthResult<AuthResponse>.Fail(
                    400,
                    "Email permission is required to sign in. Please grant email access and try again.");
            }

            var placeholderEmail = $"fb_{externalUser.ProviderUserId}@facebook.pocketbuddy.local";
            var fbUser = new ApplicationUser
            {
                UserName = placeholderEmail,
                Email = placeholderEmail,
                EmailConfirmed = false,
                DisplayName = externalUser.DisplayName?.Trim() ?? string.Empty,
                BaseCurrency = "VND",
                CycleStartDay = 1
            };

            var createFbResult = await userManager.CreateAsync(fbUser);
            if (!createFbResult.Succeeded)
            {
                var errors = string.Join(" ", createFbResult.Errors.Select(e => e.Description));
                return AuthResult<AuthResponse>.Fail(400, errors);
            }

            var addFbLoginResult = await userManager.AddLoginAsync(fbUser, loginInfo);
            if (!addFbLoginResult.Succeeded)
            {
                await userManager.DeleteAsync(fbUser);
                var errors = string.Join(" ", addFbLoginResult.Errors.Select(e => e.Description));
                return AuthResult<AuthResponse>.Fail(400, errors);
            }

            var fbResponse = await IssueTokenPairAsync(fbUser, Guid.NewGuid(), deviceName, cancellationToken);
            return AuthResult<AuthResponse>.Ok(fbResponse);
        }

        var email = externalUser.Email!.Trim();

        // 2. Auto-link to an existing account with the same verified email (prevents account takeover).
        if (!externalUser.EmailVerified)
        {
            return AuthResult<AuthResponse>.Fail(400, "External account email must be verified.");
        }

        var existingUserByEmail = await userManager.FindByEmailAsync(email);
        if (existingUserByEmail is not null)
        {
            if (await userManager.IsLockedOutAsync(existingUserByEmail))
            {
                return AuthResult<AuthResponse>.Fail(423, "Account is temporarily locked. Please try again later.");
            }

            var linkResult = await userManager.AddLoginAsync(existingUserByEmail, loginInfo);
            if (!linkResult.Succeeded)
            {
                var errors = string.Join(" ", linkResult.Errors.Select(e => e.Description));
                return AuthResult<AuthResponse>.Fail(400, errors);
            }

            if (!existingUserByEmail.EmailConfirmed)
            {
                existingUserByEmail.EmailConfirmed = true;
                await userManager.UpdateAsync(existingUserByEmail);
            }

            var linkedResponse = await IssueTokenPairAsync(existingUserByEmail, Guid.NewGuid(), deviceName, cancellationToken);
            return AuthResult<AuthResponse>.Ok(linkedResponse);
        }

        // 3. Create a new passwordless ApplicationUser and attach the external login.
        var newUser = new ApplicationUser
        {
            UserName = email,
            Email = email,
            EmailConfirmed = true,
            DisplayName = externalUser.DisplayName?.Trim() ?? string.Empty,
            BaseCurrency = "VND",
            CycleStartDay = 1
        };

        var createResult = await userManager.CreateAsync(newUser);
        if (!createResult.Succeeded)
        {
            var errors = string.Join(" ", createResult.Errors.Select(e => e.Description));
            return AuthResult<AuthResponse>.Fail(400, errors);
        }

        var addLoginResult = await userManager.AddLoginAsync(newUser, loginInfo);
        if (!addLoginResult.Succeeded)
        {
            await userManager.DeleteAsync(newUser);
            var errors = string.Join(" ", addLoginResult.Errors.Select(e => e.Description));
            return AuthResult<AuthResponse>.Fail(400, errors);
        }

        var newResponse = await IssueTokenPairAsync(newUser, Guid.NewGuid(), deviceName, cancellationToken);
        return AuthResult<AuthResponse>.Ok(newResponse);
    }

    public async Task<AuthResult<AuthResponse>> RefreshAsync(
        RefreshTokenRequest request,
        CancellationToken cancellationToken = default)
    {
        var tokenHash = jwtTokenService.HashToken(request.RefreshToken);
        var existingToken = await dbContext.RefreshTokens
            .FirstOrDefaultAsync(rt => rt.TokenHash == tokenHash, cancellationToken);

        if (existingToken is null)
        {
            return AuthResult<AuthResponse>.Fail(401, "Invalid refresh token.");
        }

        var now = DateTimeOffset.UtcNow;

        // Reuse detection: a previously revoked token was presented again.
        // Revoke all remaining active tokens in the same family to protect the account.
        if (existingToken.RevokedAt is not null)
        {
            await RevokeFamilyAsync(existingToken.FamilyId, now, "Reuse detected", cancellationToken);
            return AuthResult<AuthResponse>.Fail(401, "Refresh token reuse detected. Please log in again.");
        }

        if (existingToken.ExpiresAt <= now)
        {
            existingToken.RevokedAt = now;
            existingToken.RevokedReason = "Expired";
            await dbContext.SaveChangesAsync(cancellationToken);
            return AuthResult<AuthResponse>.Fail(401, "Refresh token has expired.");
        }

        var user = await userManager.FindByIdAsync(existingToken.UserId);
        if (user is null || await userManager.IsLockedOutAsync(user))
        {
            return AuthResult<AuthResponse>.Fail(401, "Account is not available.");
        }

        var (accessToken, accessExpiresAt) = jwtTokenService.GenerateAccessToken(user);
        var rawRefreshToken = jwtTokenService.GenerateRefreshToken();
        var refreshExpiresAt = now.AddDays(_jwtOptions.RefreshTokenDays > 0 ? _jwtOptions.RefreshTokenDays : 14);

        var replacement = new RefreshToken
        {
            Id = Guid.NewGuid(),
            UserId = user.Id,
            FamilyId = existingToken.FamilyId,
            TokenHash = jwtTokenService.HashToken(rawRefreshToken),
            CreatedAt = now,
            ExpiresAt = refreshExpiresAt,
            DeviceName = request.DeviceName?.Trim() ?? existingToken.DeviceName
        };

        existingToken.RevokedAt = now;
        existingToken.ReplacedByTokenId = replacement.Id;
        existingToken.RevokedReason = "Rotated";

        dbContext.RefreshTokens.Add(replacement);
        await dbContext.SaveChangesAsync(cancellationToken);

        var response = new AuthResponse(
            accessToken,
            rawRefreshToken,
            accessExpiresAt.ToUnixTimeMilliseconds(),
            refreshExpiresAt.ToUnixTimeMilliseconds(),
            user.ToProfileDto());

        return AuthResult<AuthResponse>.Ok(response);
    }

    public async Task<AuthResult<bool>> LogoutAsync(
        string userId,
        LogoutRequest request,
        CancellationToken cancellationToken = default)
    {
        var tokenHash = jwtTokenService.HashToken(request.RefreshToken);
        var existingToken = await dbContext.RefreshTokens
            .FirstOrDefaultAsync(rt => rt.TokenHash == tokenHash && rt.UserId == userId, cancellationToken);

        if (existingToken is not null && existingToken.RevokedAt is null)
        {
            existingToken.RevokedAt = DateTimeOffset.UtcNow;
            existingToken.RevokedReason = "Logged out";
            await dbContext.SaveChangesAsync(cancellationToken);
        }

        return AuthResult<bool>.Ok(true);
    }

    public async Task<AuthResult<UserProfileDto>> GetCurrentUserAsync(
        string userId,
        CancellationToken cancellationToken = default)
    {
        var user = await userManager.FindByIdAsync(userId);
        if (user is null)
        {
            return AuthResult<UserProfileDto>.Fail(404, "User not found.");
        }

        return AuthResult<UserProfileDto>.Ok(user.ToProfileDto());
    }

    private async Task<AuthResponse> IssueTokenPairAsync(
        ApplicationUser user,
        Guid familyId,
        string? deviceName,
        CancellationToken cancellationToken)
    {
        var now = DateTimeOffset.UtcNow;
        var (accessToken, accessExpiresAt) = jwtTokenService.GenerateAccessToken(user);
        var rawRefreshToken = jwtTokenService.GenerateRefreshToken();
        var refreshExpiresAt = now.AddDays(_jwtOptions.RefreshTokenDays > 0 ? _jwtOptions.RefreshTokenDays : 14);

        var refreshToken = new RefreshToken
        {
            Id = Guid.NewGuid(),
            UserId = user.Id,
            FamilyId = familyId,
            TokenHash = jwtTokenService.HashToken(rawRefreshToken),
            CreatedAt = now,
            ExpiresAt = refreshExpiresAt,
            DeviceName = deviceName?.Trim()
        };

        dbContext.RefreshTokens.Add(refreshToken);
        await dbContext.SaveChangesAsync(cancellationToken);

        return new AuthResponse(
            accessToken,
            rawRefreshToken,
            accessExpiresAt.ToUnixTimeMilliseconds(),
            refreshExpiresAt.ToUnixTimeMilliseconds(),
            user.ToProfileDto());
    }

    private async Task RevokeFamilyAsync(
        Guid familyId,
        DateTimeOffset revokedAt,
        string reason,
        CancellationToken cancellationToken)
    {
        var activeTokens = await dbContext.RefreshTokens
            .Where(rt => rt.FamilyId == familyId && rt.RevokedAt == null)
            .ToListAsync(cancellationToken);

        if (activeTokens.Count == 0)
        {
            return;
        }

        foreach (var token in activeTokens)
        {
            token.RevokedAt = revokedAt;
            token.RevokedReason = reason;
        }

        await dbContext.SaveChangesAsync(cancellationToken);
    }
}
