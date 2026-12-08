namespace PocketBuddy.Services.Auth;

public interface IAuthService
{
    Task<AuthResult<AuthResponse>> RegisterAsync(RegisterRequest request, CancellationToken cancellationToken = default);
    Task<AuthResult<AuthResponse>> LoginAsync(LoginRequest request, CancellationToken cancellationToken = default);
    Task<AuthResult<AuthResponse>> LoginWithGoogleAsync(GoogleLoginRequest request, CancellationToken cancellationToken = default);
    Task<AuthResult<AuthResponse>> LoginWithFacebookAsync(FacebookLoginRequest request, CancellationToken cancellationToken = default);
    Task<AuthResult<AuthResponse>> RefreshAsync(RefreshTokenRequest request, CancellationToken cancellationToken = default);
    Task<AuthResult<bool>> LogoutAsync(string userId, LogoutRequest request, CancellationToken cancellationToken = default);
    Task<AuthResult<UserProfileDto>> GetCurrentUserAsync(string userId, CancellationToken cancellationToken = default);
}
