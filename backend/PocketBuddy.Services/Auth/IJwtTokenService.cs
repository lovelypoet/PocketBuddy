using PocketBuddy.Repository.Identity;

namespace PocketBuddy.Services.Auth;

public interface IJwtTokenService
{
    (string Token, DateTimeOffset ExpiresAt) GenerateAccessToken(ApplicationUser user);
    string GenerateRefreshToken();
    string HashToken(string rawToken);
}
